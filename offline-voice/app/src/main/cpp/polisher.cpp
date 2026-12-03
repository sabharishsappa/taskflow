// Minimal llama.cpp bridge: load a chat model once, keep the (fixed) instructions in the
// KV cache, and for each phrase only process the new tokens. Greedy decoding.
#ifdef __ANDROID__
#include <jni.h>
#include <android/log.h>
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "Polisher", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "Polisher", __VA_ARGS__)
#else
#include <cstdio>
#define LOGI(...) (fprintf(stderr, __VA_ARGS__), fputc('\n', stderr))
#define LOGE(...) (fprintf(stderr, __VA_ARGS__), fputc('\n', stderr))
#endif

#include <algorithm>
#include <string>
#include <thread>
#include <vector>

#include "ggml-backend.h"
#include "llama.h"


namespace {

llama_model *g_model = nullptr;
llama_context *g_ctx = nullptr;
llama_sampler *g_sampler = nullptr;
const llama_vocab *g_vocab = nullptr;
int g_prefix_len = 0;

std::vector<llama_token> tokenize(const std::string &text, bool add_bos) {
  int n = -llama_tokenize(g_vocab, text.c_str(), (int32_t) text.size(), nullptr, 0, add_bos, true);
  std::vector<llama_token> tokens(std::max(n, 0));
  if (n > 0) {
    llama_tokenize(g_vocab, text.c_str(), (int32_t) text.size(), tokens.data(), n, add_bos, true);
  }
  return tokens;
}

bool decode_all(std::vector<llama_token> &tokens) {
  const int batch = (int) llama_n_batch(g_ctx);
  for (size_t i = 0; i < tokens.size(); i += batch) {
    int n = (int) std::min<size_t>(batch, tokens.size() - i);
    if (llama_decode(g_ctx, llama_batch_get_one(tokens.data() + i, n)) != 0) return false;
  }
  return true;
}

void free_all() {
  if (g_sampler) llama_sampler_free(g_sampler);
  if (g_ctx) llama_free(g_ctx);
  if (g_model) llama_model_free(g_model);
  g_sampler = nullptr;
  g_ctx = nullptr;
  g_model = nullptr;
  g_vocab = nullptr;
  g_prefix_len = 0;
}


}  // namespace

// ---- core API (used by JNI below and by the desktop test in CI) ----

void pl_init(const std::string &lib_dir) {
  if (lib_dir.empty()) ggml_backend_load_all();
  else ggml_backend_load_all_from_path(lib_dir.c_str());
  llama_backend_init();
}

bool pl_load(const std::string &path, const std::string &prefix) {
  free_all();
  llama_model_params mparams = llama_model_default_params();
  g_model = llama_model_load_from_file(path.c_str(), mparams);
  if (!g_model) {
    LOGE("could not load %s", path.c_str());
    return false;
  }
  g_vocab = llama_model_get_vocab(g_model);

  int threads = (int) std::clamp(std::thread::hardware_concurrency() / 2u, 2u, 6u);
  llama_context_params cparams = llama_context_default_params();
  cparams.n_ctx = 2048;
  cparams.n_batch = 512;
  cparams.n_threads = threads;
  cparams.n_threads_batch = threads;
  g_ctx = llama_init_from_model(g_model, cparams);
  if (!g_ctx) {
    LOGE("could not create context");
    free_all();
    return false;
  }

  auto sparams = llama_sampler_chain_default_params();
  g_sampler = llama_sampler_chain_init(sparams);
  llama_sampler_chain_add(g_sampler, llama_sampler_init_greedy());

  // Process the fixed instructions once; every request reuses them from the cache.
  std::vector<llama_token> tokens = tokenize(prefix, true);
  if (!decode_all(tokens)) {
    LOGE("could not process the instructions");
    free_all();
    return false;
  }
  g_prefix_len = (int) tokens.size();
  LOGI("model ready, %d threads, %d prefix tokens", threads, g_prefix_len);
  return true;
}

bool pl_complete(const std::string &turn, int max_tokens, std::string &out) {
  if (!g_ctx) return false;
  // Forget the previous request, keep the instructions.
  llama_memory_seq_rm(llama_get_memory(g_ctx), 0, g_prefix_len, -1);
  llama_sampler_reset(g_sampler);

  std::vector<llama_token> tokens = tokenize(turn, false);
  if (tokens.empty() || g_prefix_len + (int) tokens.size() + max_tokens >= (int) llama_n_ctx(g_ctx)) {
    return false;
  }
  if (!decode_all(tokens)) return false;

  char piece[256];
  for (int i = 0; i < max_tokens; i++) {
    llama_token next = llama_sampler_sample(g_sampler, g_ctx, -1);
    if (llama_vocab_is_eog(g_vocab, next)) break;
    int n = llama_token_to_piece(g_vocab, next, piece, sizeof(piece), 0, false);
    if (n > 0) out.append(piece, n);
    if (llama_decode(g_ctx, llama_batch_get_one(&next, 1)) != 0) return false;
  }
  return true;
}

void pl_free() { free_all(); }

#ifdef __ANDROID__

static std::string to_string(JNIEnv *env, jstring s) {
  const char *chars = env->GetStringUTFChars(s, nullptr);
  std::string out(chars);
  env->ReleaseStringUTFChars(s, chars);
  return out;
}

extern "C" JNIEXPORT void JNICALL
Java_com_sappa_autovoice_TextPolisher_nativeInit(JNIEnv *env, jclass, jstring lib_dir) {
  pl_init(to_string(env, lib_dir));
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_sappa_autovoice_TextPolisher_nativeLoad(JNIEnv *env, jclass, jstring model_path,
                                                jstring prefix) {
  return pl_load(to_string(env, model_path), to_string(env, prefix)) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_sappa_autovoice_TextPolisher_nativeComplete(JNIEnv *env, jclass, jstring turn,
                                                    jint max_tokens) {
  std::string out;
  if (!pl_complete(to_string(env, turn), max_tokens, out)) return nullptr;
  return env->NewStringUTF(out.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_sappa_autovoice_TextPolisher_nativeFree(JNIEnv *, jclass) { pl_free(); }

#endif
