package com.clara.maps;

import android.content.Context;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.text.TextUtils;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;

import org.json.JSONArray;
import org.json.JSONObject;
import org.osmdroid.api.IMapController;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    // Koordinat Awal: Institut Teknologi Sepuluh Nopember (ITS), Surabaya
    private static final double ITS_LAT = -7.2819705;
    private static final double ITS_LNG = 112.795323;
    private static final double DEFAULT_ZOOM = 15.0;

    // Komponen UI
    private MapView mapView;
    private TextView tvLocationName, tvLocationCoords, tvDistanceResult;
    private EditText etSearchQuery;
    private EditText etNavLat, etNavLng, etNavZoom;
    private EditText etOriginLat, etOriginLng, etDestLat, etDestLng;
    private Button btnSearch, btnGo, btnCalculateDistance;
    private ImageButton btnMapType;
    private View btnZoomIn, btnZoomOut, btnMyLocation, btnToggleTools;
    private LinearLayout layoutToolsContainer;

    // Controller & Marker Peta
    private IMapController mapController;
    private Marker originMarker;
    private Marker destinationMarker;

    // Thread Executor & Main Handler
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 1. Inisialisasi User-Agent & Preference OSMDroid
        Context ctx = getApplicationContext();
        Configuration.getInstance().load(ctx, PreferenceManager.getDefaultSharedPreferences(ctx));
        Configuration.getInstance().setUserAgentValue(getPackageName());

        setContentView(R.layout.activity_main);

        // 2. Binding Component View
        initViews();

        // 3. Setup OpenStreetMap
        initMap();

        // 4. Setup Event Listeners
        setupListeners();
    }

    private void initViews() {
        mapView = findViewById(R.id.mapView);
        tvLocationName = findViewById(R.id.tvLocationName);
        tvLocationCoords = findViewById(R.id.tvLocationCoords);
        tvDistanceResult = findViewById(R.id.tvDistanceResult);

        etSearchQuery = findViewById(R.id.etSearchQuery);
        btnSearch = findViewById(R.id.btnSearch);
        btnMapType = findViewById(R.id.btnMapType);

        btnZoomIn = findViewById(R.id.btnZoomIn);
        btnZoomOut = findViewById(R.id.btnZoomOut);
        btnMyLocation = findViewById(R.id.btnMyLocation);
        btnToggleTools = findViewById(R.id.btnToggleTools);
        layoutToolsContainer = findViewById(R.id.layoutToolsContainer);

        etNavLat = findViewById(R.id.etNavLat);
        etNavLng = findViewById(R.id.etNavLng);
        etNavZoom = findViewById(R.id.etNavZoom);
        btnGo = findViewById(R.id.btnGo);

        etOriginLat = findViewById(R.id.etOriginLat);
        etOriginLng = findViewById(R.id.etOriginLng);
        etDestLat = findViewById(R.id.etDestLat);
        etDestLng = findViewById(R.id.etDestLng);
        btnCalculateDistance = findViewById(R.id.btnCalculateDistance);
    }

    private void initMap() {
        mapView.setTileSource(TileSourceFactory.MAPNIK);
        mapView.setBuiltInZoomControls(false); // Menggunakan Floating Buttons Kustom
        mapView.setMultiTouchControls(true);

        mapController = mapView.getController();

        // Tampilkan Lokasi Awal ITS Surabaya
        gotoPeta(ITS_LAT, ITS_LNG, DEFAULT_ZOOM, "Institut Teknologi Sepuluh Nopember (ITS)", true);
    }

    private void setupListeners() {
        // Search bar action
        btnSearch.setOnClickListener(v -> goCari());
        etSearchQuery.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                goCari();
                return true;
            }
            return false;
        });

        // Floating Map Controls (iOS Style)
        btnZoomIn.setOnClickListener(v -> mapController.zoomIn());
        btnZoomOut.setOnClickListener(v -> mapController.zoomOut());
        btnMyLocation.setOnClickListener(v -> {
            gotoPeta(ITS_LAT, ITS_LNG, DEFAULT_ZOOM, "Institut Teknologi Sepuluh Nopember (ITS)", true);
            Toast.makeText(this, "Kembali ke Lokasi ITS Surabaya", Toast.LENGTH_SHORT).show();
        });

        // Toggle Tools Panel (Bottom Sheet Expansion)
        btnToggleTools.setOnClickListener(v -> {
            if (layoutToolsContainer.getVisibility() == View.VISIBLE) {
                layoutToolsContainer.setVisibility(View.GONE);
            } else {
                layoutToolsContainer.setVisibility(View.VISIBLE);
            }
        });

        // Map Tile Type Popup Menu
        btnMapType.setOnClickListener(this::showMapTypeMenu);

        // Action Buttons
        btnGo.setOnClickListener(v -> gotoLokasi());
        btnCalculateDistance.setOnClickListener(v -> processDistanceCalculation());
    }

    private void showMapTypeMenu(View anchorView) {
        PopupMenu popup = new PopupMenu(this, anchorView);
        popup.getMenuInflater().inflate(R.menu.menu_map_type, popup.getMenu());
        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_map_standard) {
                mapView.setTileSource(TileSourceFactory.MAPNIK);
                Toast.makeText(this, "Tipe Peta: Standard (Mapnik)", Toast.LENGTH_SHORT).show();
                return true;
            } else if (id == R.id.action_map_topo) {
                mapView.setTileSource(TileSourceFactory.USGS_TOPO);
                Toast.makeText(this, "Tipe Peta: Topographic (Terrain)", Toast.LENGTH_SHORT).show();
                return true;
            } else if (id == R.id.action_map_sat) {
                mapView.setTileSource(TileSourceFactory.USGS_SAT);
                Toast.makeText(this, "Tipe Peta: Satellite (USGS Sat)", Toast.LENGTH_SHORT).show();
                return true;
            }
            return false;
        });
        popup.show();
    }

    // ==========================================
    // FITUR 1 & 2: PERPINDAHAN KOORDINAT & MARKER
    // ==========================================
    public void gotoPeta(double lat, double lng, double zoom, String title, boolean clearPrevious) {
        GeoPoint point = new GeoPoint(lat, lng);

        if (clearPrevious) {
            mapView.getOverlays().clear();
        }

        mapController.setZoom(zoom);
        mapController.setCenter(point);

        // Marker Interaktif
        Marker marker = new Marker(mapView);
        marker.setPosition(point);
        marker.setTitle(title);
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        marker.setOnMarkerClickListener((m, mapView1) -> {
            m.showInfoWindow();
            return true;
        });

        mapView.getOverlays().add(marker);
        mapView.invalidate();

        // Update UI Panel Informasi
        tvLocationName.setText(title);
        tvLocationCoords.setText(String.format(Locale.getDefault(), "Lat: %.7f, Lng: %.7f", lat, lng));

        // Sync ke Form Navigasi
        etNavLat.setText(String.valueOf(lat));
        etNavLng.setText(String.valueOf(lng));
        etNavZoom.setText(String.valueOf((int) zoom));
    }

    public void gotoLokasi() {
        String latStr = etNavLat.getText().toString().trim();
        String lngStr = etNavLng.getText().toString().trim();
        String zoomStr = etNavZoom.getText().toString().trim();

        if (TextUtils.isEmpty(latStr) || TextUtils.isEmpty(lngStr)) {
            Toast.makeText(this, "Kolom Latitude dan Longitude wajib diisi!", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            double lat = Double.parseDouble(latStr);
            double lng = Double.parseDouble(lngStr);
            double zoom = TextUtils.isEmpty(zoomStr) ? DEFAULT_ZOOM : Double.parseDouble(zoomStr);

            if (!isValidCoordinates(lat, lng)) {
                Toast.makeText(this, "Koordinat tidak valid! Lat [-90 s/d 90], Lng [-180 s/d 180]", Toast.LENGTH_SHORT).show();
                return;
            }

            if (zoom < 1 || zoom > 20) {
                Toast.makeText(this, "Level zoom harus 1 s/d 20!", Toast.LENGTH_SHORT).show();
                return;
            }

            gotoPeta(lat, lng, zoom, "Lokasi Input Kustom", true);
            Toast.makeText(this, "Berpindah ke: " + lat + ", " + lng, Toast.LENGTH_SHORT).show();
            hideKeyboard();

        } catch (NumberFormatException e) {
            Toast.makeText(this, "Format angka tidak valid!", Toast.LENGTH_SHORT).show();
        }
    }

    // ==========================================
    // FITUR 3: PENCHARIAN LOKASI (NOMINATIM GEOCODING API)
    // ==========================================
    public void goCari() {
        String query = etSearchQuery.getText().toString().trim();
        if (TextUtils.isEmpty(query)) {
            Toast.makeText(this, "Masukkan nama lokasi atau alamat!", Toast.LENGTH_SHORT).show();
            return;
        }

        Toast.makeText(this, "Mencari lokasi: " + query + "...", Toast.LENGTH_SHORT).show();
        hideKeyboard();

        // High Performance Background Worker for HTTP Request
        executorService.execute(() -> {
            try {
                String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.name());
                String urlString = "https://nominatim.openstreetmap.org/search?format=json&q=" + encodedQuery + "&limit=1";

                URL url = new URL(urlString);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                // Wajib sesuai ketentuan User-Agent Nominatim
                conn.setRequestProperty("User-Agent", "ExploreMapApp/1.0 (" + getPackageName() + ")");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);

                int responseCode = conn.getResponseCode();
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder response = new StringBuilder();
                    String line;
                    while ((line = in.readLine()) != null) {
                        response.append(line);
                    }
                    in.close();

                    JSONArray jsonArray = new JSONArray(response.toString());
                    if (jsonArray.length() > 0) {
                        JSONObject resultObj = jsonArray.getJSONObject(0);
                        double lat = resultObj.getDouble("lat");
                        double lng = resultObj.getDouble("lon");
                        String displayName = resultObj.getString("display_name");

                        mainHandler.post(() -> {
                            gotoPeta(lat, lng, 16.0, displayName, true);
                            Toast.makeText(MainActivity.this, "Lokasi ditemukan!", Toast.LENGTH_SHORT).show();
                        });
                    } else {
                        mainHandler.post(() -> Toast.makeText(MainActivity.this, "Lokasi tidak ditemukan!", Toast.LENGTH_SHORT).show());
                    }
                } else {
                    mainHandler.post(() -> Toast.makeText(MainActivity.this, "Gagal koneksi (Error " + responseCode + ")", Toast.LENGTH_SHORT).show());
                }
            } catch (Exception e) {
                mainHandler.post(() -> Toast.makeText(MainActivity.this, "Gagal mencari: Periksa jaringan internet!", Toast.LENGTH_SHORT).show());
            }
        });
    }

    // ==========================================
    // FITUR 4: MENHITUNG JARAK DUA LOKASI
    // ==========================================
    private void processDistanceCalculation() {
        String originLatStr = etOriginLat.getText().toString().trim();
        String originLngStr = etOriginLng.getText().toString().trim();
        String destLatStr = etDestLat.getText().toString().trim();
        String destLngStr = etDestLng.getText().toString().trim();

        if (TextUtils.isEmpty(originLatStr) || TextUtils.isEmpty(originLngStr) ||
            TextUtils.isEmpty(destLatStr) || TextUtils.isEmpty(destLngStr)) {
            Toast.makeText(this, "Harap isi seluruh koordinat asal dan tujuan!", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            double oLat = Double.parseDouble(originLatStr);
            double oLng = Double.parseDouble(originLngStr);
            double dLat = Double.parseDouble(destLatStr);
            double dLng = Double.parseDouble(destLngStr);

            if (!isValidCoordinates(oLat, oLng) || !isValidCoordinates(dLat, dLng)) {
                Toast.makeText(this, "Koordinat tidak valid!", Toast.LENGTH_SHORT).show();
                return;
            }

            hitungJarak(oLat, oLng, dLat, dLng);
            hideKeyboard();
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Format angka koordinat salah!", Toast.LENGTH_SHORT).show();
        }
    }

    public void hitungJarak(double latAsal, double lngAsal, double latTujuan, double lngTujuan) {
        Location locAsal = new Location("Asal");
        locAsal.setLatitude(latAsal);
        locAsal.setLongitude(lngAsal);

        Location locTujuan = new Location("Tujuan");
        locTujuan.setLatitude(latTujuan);
        locTujuan.setLongitude(lngTujuan);

        // Hitung jarak garis lurus (geodesik)
        float distanceMeters = locAsal.distanceTo(locTujuan);
        double distanceKm = distanceMeters / 1000.0;

        String hasilText = String.format(Locale.getDefault(),
                "Hasil Perhitungan Jarak:\n• Meter: %.2f m\n• Kilometer: %.2f km\n(Jarak Garis Lurus)",
                distanceMeters, distanceKm);
        tvDistanceResult.setText(hasilText);

        // Marker Lokasi Asal & Tujuan
        mapView.getOverlays().clear();

        GeoPoint pointAsal = new GeoPoint(latAsal, lngAsal);
        GeoPoint pointTujuan = new GeoPoint(latTujuan, lngTujuan);

        originMarker = new Marker(mapView);
        originMarker.setPosition(pointAsal);
        originMarker.setTitle("Lokasi Asal");
        mapView.getOverlays().add(originMarker);

        destinationMarker = new Marker(mapView);
        destinationMarker.setPosition(pointTujuan);
        destinationMarker.setTitle("Lokasi Tujuan");
        mapView.getOverlays().add(destinationMarker);

        // Center ke tengah antara 2 titik
        double midLat = (latAsal + latTujuan) / 2.0;
        double midLng = (lngAsal + lngTujuan) / 2.0;
        mapController.setCenter(new GeoPoint(midLat, midLng));
        mapController.setZoom(12.0);

        mapView.invalidate();
    }

    // ==========================================
    // LIFECYCLE MANAGEMENT OSMDROID
    // ==========================================
    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) {
            mapView.onResume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mapView != null) {
            mapView.onPause();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executorService.shutdown();
    }

    // Utility Functions
    private boolean isValidCoordinates(double lat, double lng) {
        return lat >= -90.0 && lat <= 90.0 && lng >= -180.0 && lng <= 180.0;
    }

    private void hideKeyboard() {
        View view = getCurrentFocus();
        if (view != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        }
    }
}
