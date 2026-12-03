// Desktop check of the clean-up step, run in CI: same C++ code and prompt as the app.
#include <chrono>
#include <fstream>
#include <iostream>
#include <sstream>

#include "../app/src/main/cpp/polisher.cpp"

static std::string slurp(const char *path) {
  std::ifstream f(path);
  std::stringstream ss;
  ss << f.rdbuf();
  return ss.str();
}

int main(int argc, char **argv) {
  if (argc < 5) {
    std::cerr << "usage: host_test model.gguf prefix.txt turn.txt phrases.txt\n";
    return 2;
  }
  llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
  pl_init("");
  if (!pl_load(argv[1], slurp(argv[2]))) return 1;
  std::string turn = slurp(argv[3]);
  std::ifstream phrases(argv[4]);
  std::string line;
  while (std::getline(phrases, line)) {
    if (line.empty()) continue;
    std::string prompt = turn;
    prompt.replace(prompt.find("{TEXT}"), 6, line);
    std::string out;
    auto t0 = std::chrono::steady_clock::now();
    bool ok = pl_complete(prompt, 200, out);
    auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now() - t0).count();
    std::cout << "IN : " << line << "\nOUT: " << (ok ? out : "<failed>") << "  (" << ms << " ms)\n\n";
  }
  pl_free();
  return 0;
}
