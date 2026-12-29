package ph.kuhadala.app.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import ph.kuhadala.app.ui.theme.Spacing
import java.util.Locale

// Monkayo Poblacion town center fallback coordinates
private const val MONKAYO_LAT = 7.8266
private const val MONKAYO_LNG = 126.0531

/**
 * Full-screen interactive OpenStreetMap pin-drop dialog (100% free, no Google Maps API key needed).
 * Users can drag the map under the center pin, tap anywhere, or snap to their live GPS location.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MapPinPickerDialog(
    initialLat: Double? = null,
    initialLng: Double? = null,
    onDismiss: () -> Unit,
    onConfirm: (lat: Double, lng: Double, suggestedAddress: String?) -> Unit,
) {
    val context = LocalContext.current
    var lat by remember { mutableDoubleStateOf(initialLat ?: MONKAYO_LAT) }
    var lng by remember { mutableDoubleStateOf(initialLng ?: MONKAYO_LNG) }
    var addressPreview by remember { mutableStateOf<String?>(null) }
    var gpsStatus by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var satellite by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun runSearch() {
        val q = searchQuery.trim()
        if (q.isEmpty()) return
        gpsStatus = "Searching Monkayo for \"$q\"..."
        val escaped = q.replace("\\", "\\\\").replace("'", "\\'")
        webViewRef?.evaluateJavascript("window.searchPlace('$escaped');", null)
    }

    fun moveMapToGps() {
        val loc = getBestLastKnownLocation(context)
        if (loc != null) {
            lat = loc.latitude
            lng = loc.longitude
            gpsStatus = null
            webViewRef?.evaluateJavascript("window.setPin(${loc.latitude}, ${loc.longitude});", null)
        } else {
            gpsStatus = "GPS signal not ready yet — drag the map to your exact house."
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            moveMapToGps()
        } else {
            gpsStatus = "Location permission denied — drag the map manually to pin."
        }
    }

    fun requestGps() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            moveMapToGps()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Pin delivery location") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close")
                        }
                    },
                )
            },
            bottomBar = {
                Surface(tonalElevation = 4.dp, shadowElevation = 8.dp) {
                    Column(
                        Modifier.fillMaxWidth().padding(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    addressPreview ?: "Drag map or tap your exact house / gate",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    String.format(Locale.US, "Pin: %.5f, %.5f", lat, lng),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        gpsStatus?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        PrimaryButton(
                            text = "Confirm this pin",
                            onClick = { onConfirm(lat, lng, addressPreview) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Column(Modifier.fillMaxSize().padding(innerPadding)) {
                Surface(tonalElevation = 2.dp) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search street or landmark in Monkayo") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                            trailingIcon = {
                                IconButton(onClick = { runSearch() }) {
                                    Icon(Icons.Filled.Search, contentDescription = "Search")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                settings.userAgentString = "${settings.userAgentString} KuhadalaApp/1.0"
                                webViewClient = WebViewClient()
                                addJavascriptInterface(
                                    object {
                                        @JavascriptInterface
                                        fun onPinMoved(newLat: Double, newLng: Double) {
                                            post {
                                                lat = newLat
                                                lng = newLng
                                            }
                                        }

                                        @JavascriptInterface
                                        fun onAddressResolved(addr: String) {
                                            post {
                                                addressPreview = addr.trim().ifBlank { null }
                                            }
                                        }

                                        @JavascriptInterface
                                        fun onSearchStatus(msg: String) {
                                            post {
                                                gpsStatus = msg.trim().ifBlank { null }
                                            }
                                        }
                                    },
                                    "AndroidBridge",
                                )
                                loadDataWithBaseURL(
                                    "https://unpkg.com/",
                                    buildMapLibreHtml(initialLat ?: MONKAYO_LAT, initialLng ?: MONKAYO_LNG),
                                    "text/html",
                                    "UTF-8",
                                    null,
                                )
                                webViewRef = this
                            }
                        },
                    )

                    // Fixed center pin (Grab / Foodpanda style)
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = "Delivery pin",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(44.dp)
                            .padding(bottom = 18.dp),
                    )

                    // Floating controls: Street/Satellite toggle + My GPS
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        FloatingActionButton(
                            onClick = {
                                satellite = !satellite
                                webViewRef?.evaluateJavascript("window.setSatellite($satellite);", null)
                            },
                            shape = CircleShape,
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = if (satellite) "Switch to street map" else "Switch to satellite view")
                        }
                        FloatingActionButton(
                            onClick = { requestGps() },
                            shape = CircleShape,
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = "Use my current GPS location")
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun getBestLastKnownLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
    var best: Location? = null
    for (p in providers) {
        val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
        if (best == null || loc.accuracy < best.accuracy) {
            best = loc
        }
    }
    return best
}

private fun buildMapLibreHtml(startLat: Double, startLng: Double): String = """
<!doctype html>
<html>
<head>
  <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no" />
  <link rel="stylesheet" href="https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.css" />
  <style>
    html, body, #map { margin: 0; padding: 0; width: 100vw; height: 100vh; background: #e8ecef; }
  </style>
</head>
<body>
  <div id="map"></div>
  <script src="https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.js"></script>
  <script>
    const OPENFREEMAP_STYLE = 'https://tiles.openfreemap.org/styles/liberty';
    const SATELLITE_STYLE = {
      version: 8,
      sources: {
        esriSat: {
          type: 'raster',
          tiles: ['https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}'],
          tileSize: 256,
          attribution: '&copy; Esri'
        },
        esriRoads: {
          type: 'raster',
          tiles: ['https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/{z}/{y}/{x}'],
          tileSize: 256
        },
        esriLabels: {
          type: 'raster',
          tiles: ['https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}'],
          tileSize: 256
        }
      },
      layers: [
        { id: 'sat', type: 'raster', source: 'esriSat' },
        { id: 'roads', type: 'raster', source: 'esriRoads' },
        { id: 'labels', type: 'raster', source: 'esriLabels' }
      ]
    };

    const map = new maplibregl.Map({
      container: 'map',
      style: OPENFREEMAP_STYLE,
      center: [$startLng, $startLat],
      zoom: 16
    });
    map.addControl(new maplibregl.NavigationControl({ showCompass: false }), 'top-left');

    let timer = null;
    function notifyCenter() {
      const c = map.getCenter();
      if (window.AndroidBridge) {
        window.AndroidBridge.onPinMoved(c.lat, c.lng);
      }
      clearTimeout(timer);
      timer = setTimeout(() => reverseGeocode(c.lat, c.lng), 450);
    }

    function reverseGeocode(lat, lng) {
      fetch('https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=' + lat + '&lon=' + lng, {
        headers: { 'Accept-Language': 'en' }
      })
        .then(r => r.ok ? r.json() : null)
        .then(data => {
          if (!data || !window.AndroidBridge) return;
          const a = data.address || {};
          const parts = [a.road || a.pedestrian || a.neighbourhood || a.hamlet, a.suburb || a.village].filter(Boolean);
          const text = parts.length > 0 ? parts.join(', ') : (data.display_name ? data.display_name.split(',').slice(0, 2).join(', ') : '');
          window.AndroidBridge.onAddressResolved(text);
        })
        .catch(() => {});
    }

    map.on('moveend', notifyCenter);
    map.on('click', (e) => {
      map.easeTo({ center: [e.lngLat.lng, e.lngLat.lat], duration: 300 });
    });

    window.setSatellite = function(on) {
      map.setStyle(on ? SATELLITE_STYLE : OPENFREEMAP_STYLE);
    };

    window.setPin = function(lat, lng) {
      map.flyTo({ center: [lng, lat], zoom: 17, duration: 500 });
    };

    window.searchPlace = function(query) {
      const q = encodeURIComponent(query + ', Monkayo, Davao de Oro, Philippines');
      fetch('https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q=' + q, {
        headers: { 'Accept-Language': 'en' }
      })
        .then(r => r.ok ? r.json() : [])
        .then(results => {
          if (results && results.length > 0) {
            const first = results[0];
            map.flyTo({ center: [parseFloat(first.lon), parseFloat(first.lat)], zoom: 17, duration: 500 });
            if (window.AndroidBridge) window.AndroidBridge.onSearchStatus('');
          } else if (window.AndroidBridge) {
            window.AndroidBridge.onSearchStatus('Place not found — try dragging the map or tapping My GPS.');
          }
        })
        .catch(() => {
          if (window.AndroidBridge) window.AndroidBridge.onSearchStatus('Search offline — drag the map manually to pin.');
        });
    };

    map.on('load', () => {
      map.resize();
      notifyCenter();
    });
  </script>
</body>
</html>
""".trimIndent()
