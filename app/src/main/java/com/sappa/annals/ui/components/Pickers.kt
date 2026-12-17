package com.sappa.annals.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.sappa.annals.data.db.CategoryEntity
import com.sappa.annals.ui.theme.LocalAnnalsColors
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/** Category as a single dropdown field instead of a row of chips. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDropdown(categories: List<CategoryEntity>, selectedId: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val sel = categories.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(open, { open = it }, modifier) {
        OutlinedTextField(
            value = sel?.name ?: "No category",
            onValueChange = {},
            readOnly = true,
            label = { Text("Category") },
            leadingIcon = { Icon(sel?.let { categoryIcon(it.icon) } ?: Icons.Outlined.Category, null, tint = sel?.color?.asColor() ?: MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            shape = MaterialTheme.shapes.medium,
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("No category") }, leadingIcon = { Icon(Icons.Outlined.Close, null) }, onClick = { onSelect(null); open = false })
            categories.forEach { c ->
                DropdownMenuItem(
                    text = { Text(c.name) },
                    leadingIcon = { Icon(categoryIcon(c.icon), null, tint = c.color.asColor()) },
                    onClick = { onSelect(c.id); open = false },
                )
            }
        }
    }
}

/** "Add detail" button that opens a dropdown of suggested fields. */
@Composable
fun AddFieldDropdown(suggestions: List<String>, onAdd: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) {
            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add detail")
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("Custom field…") }, onClick = { onAdd(""); open = false })
            if (suggestions.isNotEmpty()) HorizontalDivider()
            suggestions.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = { onAdd(s); open = false }) }
        }
    }
}

object Geo {
    private val pair = Regex("""(-?\d{1,2}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)""")

    /** Accepts "12.97, 77.59", "geo:12.97,77.59", or a maps link containing "@12.97,77.59" / "q=12.97,77.59". */
    fun parse(text: String): Pair<Double, Double>? {
        val m = pair.find(text.replace("%2C", ",", ignoreCase = true)) ?: return null
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lng = m.groupValues[2].toDoubleOrNull() ?: return null
        return if (lat in -90.0..90.0 && lng in -180.0..180.0) lat to lng else null
    }

    fun format(lat: Double, lng: Double) = String.format(Locale.US, "%.5f, %.5f", lat, lng)

    fun openInMaps(context: Context, lat: Double?, lng: Double?, label: String) {
        val uri = if (lat != null && lng != null) {
            Uri.parse("geo:$lat,$lng?q=$lat,$lng(" + Uri.encode(label.ifBlank { "Entry" }) + ")")
        } else Uri.parse("geo:0,0?q=" + Uri.encode(label))
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** One GPS fix using the device's own receiver; works without internet. */
    @SuppressLint("MissingPermission")
    suspend fun currentFix(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null
        val exec = Executors.newSingleThreadExecutor()
        try {
            for (p in providers) {
                val fix = withTimeoutOrNull(25_000) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val signal = android.os.CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        LocationManagerCompat.getCurrentLocation(lm, p, signal, exec) { loc -> if (cont.isActive) cont.resume(loc) }
                    }
                }
                if (fix != null) return fix
            }
            return providers.firstNotNullOfOrNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        } finally {
            exec.shutdown()
        }
    }
}

/** Place name plus an optional map pin captured offline. */
@Composable
fun LocationEditor(
    place: String, onPlace: (String) -> Unit,
    lat: Double?, lng: Double?, onPin: (Double?, Double?) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var locating by remember { mutableStateOf(false) }
    var coordText by remember(lat, lng) { mutableStateOf(if (lat != null && lng != null) Geo.format(lat, lng) else "") }

    fun locate() {
        locating = true
        scope.launch {
            val fix = Geo.currentFix(context)
            locating = false
            if (fix == null) onMessage("Couldn't get a location fix. Turn on Location, or step outside for a GPS signal.")
            else onPin(fix.latitude, fix.longitude)
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) locate() else onMessage("Location permission was not granted")
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(place, onPlace, Modifier.fillMaxWidth(), label = { Text("Place name (optional)") }, leadingIcon = { Icon(Icons.Outlined.Place, null) }, singleLine = true, shape = MaterialTheme.shapes.medium)
        OutlinedTextField(
            coordText,
            { t -> coordText = t; if (t.isBlank()) onPin(null, null) else Geo.parse(t)?.let { onPin(it.first, it.second) } },
            Modifier.fillMaxWidth(),
            label = { Text("Map pin: coordinates or a maps link") },
            leadingIcon = { Icon(Icons.Outlined.Map, null) },
            trailingIcon = { if (coordText.isNotEmpty()) IconButton(onClick = { coordText = ""; onPin(null, null) }) { Icon(Icons.Outlined.Close, "Remove pin") } },
            isError = coordText.isNotBlank() && Geo.parse(coordText) == null,
            singleLine = true, shape = MaterialTheme.shapes.medium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(enabled = !locating, onClick = {
                val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
                if (granted) locate() else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }) {
                if (locating) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Icon(Icons.Outlined.MyLocation, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp)); Text(if (locating) "Locating…" else "Use current location")
            }
            if (lat != null && lng != null) TextButton(onClick = { Geo.openInMaps(context, lat, lng, place) }) { Text("Preview") }
        }
        Text("Uses your phone's GPS, no internet needed. Nothing is sent anywhere.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Read-only location card on the entry page, with an offline pin graphic and "Open in maps". */
@Composable
fun LocationCard(place: String, lat: Double?, lng: Double?) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val grid = LocalAnnalsColors.current.cardBorder
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, grid), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(64.dp)) {
                    val step = size.width / 4
                    for (i in 1..3) {
                        drawLine(grid, Offset(step * i, 0f), Offset(step * i, size.height), 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                        drawLine(grid, Offset(0f, step * i), Offset(size.width, step * i), 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    }
                    drawCircle(accent.copy(alpha = 0.18f), radius = size.minDimension / 3)
                    drawCircle(accent, radius = size.minDimension / 3, style = Stroke(2f))
                }
                Icon(Icons.Outlined.Place, null, tint = accent, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(place.ifBlank { "Pinned location" }, style = MaterialTheme.typography.titleSmall)
                if (lat != null && lng != null) Text(Geo.format(lat, lng), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row {
                    TextButton(onClick = { Geo.openInMaps(context, lat, lng, place) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) { Text("Open in maps") }
                    if (lat != null && lng != null) IconButton(onClick = {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Coordinates", Geo.format(lat, lng)))
                    }) { Icon(Icons.Outlined.ContentCopy, "Copy coordinates", Modifier.size(18.dp)) }
                }
            }
        }
    }
}
