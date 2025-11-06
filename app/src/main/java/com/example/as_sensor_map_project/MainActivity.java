package com.example.as_sensor_map_project;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Vibrator;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.Circle;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * ACTIVIDAD PRINCIPAL - ShakeToFind
 * Versión SIMPLIFICADA sin play-services-location
 */
public class MainActivity extends AppCompatActivity implements OnMapReadyCallback, LocationListener {

    // ===== VARIABLES DE GOOGLE MAPS =====
    private GoogleMap mMap;
    private LocationManager locationManager;
    private LatLng currentLocation;

    // ===== VARIABLES DE SENSORES =====
    private SensorManager sensorManager;
    private Sensor accelerometer;
    private ShakeDetector shakeDetector;
    private Vibrator vibrator;

    // ===== VARIABLES DE TESOROS =====
    private List<Treasure> treasures;
    private List<Marker> treasureMarkers;
    private int treasuresFound = 0;
    private Polyline pathToTreasure; // Línea que muestra el camino al tesoro
    private Treasure targetTreasure; // Tesoro objetivo actual
    private Treasure pendingTreasureToValidate; // Tesoro que está siendo validado por QR

    // ===== VARIABLES DE UI =====
    private TextView tvScore;
    private TextView tvInstruction;
    private Button btnPlaceTreasure;

    // ===== CONSTANTES =====
    private static final int LOCATION_PERMISSION_CODE = 100;
    private static final int CAMERA_PERMISSION_CODE = 200;
    private static final int BARCODE_SCANNER_REQUEST_CODE = 300;
    private static final float TREASURE_DETECTION_RADIUS = 50; // metros

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // ===== INICIALIZAR COMPONENTES =====
        initializeUI();
        initializeSensors();
        initializeTreasures();
        initializeMap();
        initializeLocation();
    }

    /**
     * PASO 1: Inicializar elementos de la interfaz
     */
    private void initializeUI() {
        tvScore = findViewById(R.id.tvScore);
        tvInstruction = findViewById(R.id.tvInstruction);
        btnPlaceTreasure = findViewById(R.id.btnPlaceTreasure);

        // Configurar botón para colocar tesoros
        btnPlaceTreasure.setOnClickListener(v -> placeTreasureAtCurrentLocation());

        // Actualizar instrucciones más claras
        tvInstruction.setText("🗺️ Toca el mapa o usa el botón para colocar tesoros");
    }

    /**
     * PASO 2: Inicializar sensores (acelerómetro y detector de sacudidas)
     */
    private void initializeSensors() {
        // Obtener el gestor de sensores del sistema
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);

        // Obtener el acelerómetro
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);

        // Obtener el vibrador
        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);

        // Crear detector de sacudidas
        shakeDetector = new ShakeDetector(new ShakeDetector.OnShakeListener() {
            @Override
            public void onShake() {
                // Cuando detecta sacudida, buscar tesoros
                onShakeDetected();
            }
        });
    }

    /**
     * PASO 3: Inicializar lista de tesoros
     */
    private void initializeTreasures() {
        treasures = new ArrayList<>();
        treasureMarkers = new ArrayList<>();
    }

    /**
     * PASO 4: Inicializar el mapa de Google
     */
    private void initializeMap() {
        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.map);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }
    }

    /**
     * PASO 5: Inicializar servicios de ubicación (usando LocationManager del sistema)
     */
    private void initializeLocation() {
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        requestLocationPermission();
    }

    /**
     * Solicitar permiso de ubicación al usuario
     */
    private void requestLocationPermission() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    LOCATION_PERMISSION_CODE);
        } else {
            startLocationUpdates();
        }
    }

    /**
     * Callback cuando el usuario responde a la solicitud de permisos
     */
    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startLocationUpdates();
            } else {
                Toast.makeText(this, "Permiso de ubicación denegado", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == CAMERA_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Si se otorgó el permiso de cámara, abrir escáner
                if (pendingTreasureToValidate != null) {
                    openBarcodeScanner();
                }
            } else {
                Toast.makeText(this, "Permiso de cámara denegado. No se puede escanear QR.", Toast.LENGTH_SHORT).show();
                pendingTreasureToValidate = null;
            }
        }
    }

    /**
     * Iniciar actualizaciones de ubicación usando LocationManager
     */
    private void startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {

            // Obtener última ubicación conocida
            Location lastKnownLocation = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (lastKnownLocation == null) {
                lastKnownLocation = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            }

            if (lastKnownLocation != null) {
                currentLocation = new LatLng(lastKnownLocation.getLatitude(),
                        lastKnownLocation.getLongitude());
                updateMapLocation();
            }

            // Solicitar actualizaciones de ubicación
            // Cada 5 segundos O cada 10 metros de movimiento
            locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    5000,  // 5 segundos
                    10,    // 10 metros
                    this
            );

            // También usar NETWORK como respaldo
            locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    5000,
                    10,
                    this
            );
        }
    }

    /**
     * Actualizar la cámara del mapa a la ubicación actual
     */
    private void updateMapLocation() {
        if (mMap != null && currentLocation != null) {
            mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(currentLocation, 18));

            // ⭐ OPCIONAL: Colocar tesoros aleatorios al obtener ubicación por primera vez
            // Descomenta las líneas de abajo para generar tesoros automáticamente
            // if (treasures.isEmpty()) {
            //     placeRandomTreasuresAround(currentLocation, 5);
            // }
        }
    }

    /**
     * ⭐ NUEVO: Colocar tesoros aleatorios alrededor de una ubicación
     * @param center Centro desde donde generar tesoros
     * @param count Cantidad de tesoros a generar
     */
    private void placeRandomTreasuresAround(LatLng center, int count) {
        Random random = new Random();

        for (int i = 0; i < count; i++) {
            // Generar desplazamiento aleatorio (entre 20 y 100 metros)
            double distance = 20 + random.nextDouble() * 80; // 20-100 metros
            double angle = random.nextDouble() * 2 * Math.PI; // Ángulo aleatorio

            // Calcular nueva posición (aproximación simple)
            double latOffset = (distance / 111000.0) * Math.cos(angle);
            double lngOffset = (distance / (111000.0 * Math.cos(Math.toRadians(center.latitude)))) * Math.sin(angle);

            LatLng treasureLocation = new LatLng(
                    center.latitude + latOffset,
                    center.longitude + lngOffset
            );

            placeTreasureAtLocation(treasureLocation);
        }

        Toast.makeText(this, "🎯 " + count + " tesoros generados cerca! ¡Explora y sacude!", Toast.LENGTH_LONG).show();
    }

    /**
     * Callback cuando el mapa está listo
     */
    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        mMap = googleMap;

        // Configurar el mapa
        mMap.getUiSettings().setZoomControlsEnabled(true);
        mMap.getUiSettings().setCompassEnabled(true);
        mMap.getUiSettings().setMyLocationButtonEnabled(true);

        // Habilitar ubicación si hay permiso
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            mMap.setMyLocationEnabled(true);
            startLocationUpdates();
        }

        // ⭐ NUEVO: Colocar tesoro tocando el mapa
        mMap.setOnMapClickListener(new GoogleMap.OnMapClickListener() {
            @Override
            public void onMapClick(@NonNull LatLng latLng) {
                placeTreasureAtLocation(latLng);
            }
        });

        // ⭐ NUEVO: Al tocar un marcador, establecerlo como objetivo
        mMap.setOnMarkerClickListener(new GoogleMap.OnMarkerClickListener() {
            @Override
            public boolean onMarkerClick(@NonNull Marker marker) {
                // Buscar qué tesoro es
                for (int i = 0; i < treasureMarkers.size(); i++) {
                    if (treasureMarkers.get(i).equals(marker)) {
                        Treasure treasure = treasures.get(i);
                        if (!treasure.isFound()) {
                            setTargetTreasure(treasure);
                            Toast.makeText(MainActivity.this,
                                    "🎯 Objetivo: " + marker.getTitle(),
                                    Toast.LENGTH_SHORT).show();
                        }
                        break;
                    }
                }
                return false; // Permite que se muestre la ventana de info
            }
        });
    }

    // ===== IMPLEMENTACIÓN DE LocationListener =====

    /**
     * Se llama cuando cambia la ubicación
     */
    @Override
    public void onLocationChanged(@NonNull Location location) {
        currentLocation = new LatLng(location.getLatitude(), location.getLongitude());

        // ⭐ Actualizar el camino si hay un tesoro objetivo
        if (targetTreasure != null && !targetTreasure.isFound()) {
            updatePathToTreasure();
        }
    }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) {
        // Método obsoleto pero requerido por la interfaz
    }

    @Override
    public void onProviderEnabled(@NonNull String provider) {
        Toast.makeText(this, "GPS activado", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onProviderDisabled(@NonNull String provider) {
        Toast.makeText(this, "GPS desactivado", Toast.LENGTH_SHORT).show();
    }

    // ===== FIN LocationListener =====

    /**
     * Colocar un tesoro en la ubicación actual
     */
    private void placeTreasureAtCurrentLocation() {
        if (currentLocation == null) {
            Toast.makeText(this, "Esperando ubicación GPS...", Toast.LENGTH_SHORT).show();
            return;
        }
        placeTreasureAtLocation(currentLocation);
    }

    /**
     * ⭐ NUEVO: Colocar tesoro en una ubicación específica
     */
    private void placeTreasureAtLocation(LatLng location) {
        // Crear nuevo tesoro
        String treasureId = "treasure_" + (treasures.size() + 1);
        Treasure newTreasure = new Treasure(location, treasureId);
        treasures.add(newTreasure);

        // Agregar marcador en el mapa
        Marker marker = mMap.addMarker(new MarkerOptions()
                .position(location)
                .title("💎 Tesoro " + treasures.size())
                .snippet("¡Tócame para ir hacia mí!")
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_YELLOW)));
        treasureMarkers.add(marker);

        Toast.makeText(this, "¡Tesoro #" + treasures.size() + " colocado! Tócalo para ir hacia él", Toast.LENGTH_LONG).show();

        // Vibrar brevemente
        vibrator.vibrate(100);

        // Mostrar ventana de información del marcador
        if (marker != null) {
            marker.showInfoWindow();
        }

        // Si es el primer tesoro, establecerlo como objetivo automáticamente
        if (treasures.size() == 1 && currentLocation != null) {
            setTargetTreasure(newTreasure);
        }
    }

    /**
     * ⭐ NUEVO: Establecer un tesoro como objetivo y dibujar ruta
     */
    private void setTargetTreasure(Treasure treasure) {
        targetTreasure = treasure;
        updatePathToTreasure();

        // Calcular distancia
        if (currentLocation != null) {
            float distance = treasure.distanceTo(currentLocation);
            tvInstruction.setText(String.format("🎯 Objetivo: %.0f metros. ¡Sacude al llegar!", distance));
        }
    }

    /**
     * ⭐ NUEVO: Actualizar la línea que muestra el camino al tesoro
     */
    private void updatePathToTreasure() {
        // Remover línea anterior si existe
        if (pathToTreasure != null) {
            pathToTreasure.remove();
        }

        // Si no hay ubicación actual o tesoro objetivo, no hacer nada
        if (currentLocation == null || targetTreasure == null) {
            return;
        }

        // Calcular distancia
        float distance = targetTreasure.distanceTo(currentLocation);

        // Actualizar texto de instrucción
        tvInstruction.setText(String.format("🎯 Objetivo: %.0f metros. ¡Sacude al llegar!", distance));

        // Elegir color según distancia
        int pathColor;
        if (distance < 20) {
            pathColor = Color.rgb(76, 175, 80); // Verde - MUY CERCA
        } else if (distance < 50) {
            pathColor = Color.rgb(255, 193, 7); // Amarillo - CERCA
        } else if (distance < 100) {
            pathColor = Color.rgb(255, 152, 0); // Naranja - MEDIO
        } else {
            pathColor = Color.rgb(244, 67, 54); // Rojo - LEJOS
        }

        // Dibujar línea desde ubicación actual hasta el tesoro
        PolylineOptions polylineOptions = new PolylineOptions()
                .add(currentLocation)
                .add(targetTreasure.getPosition())
                .width(8)
                .color(pathColor)
                .geodesic(true); // Línea curva que sigue la curvatura de la Tierra

        pathToTreasure = mMap.addPolyline(polylineOptions);
    }

    /**
     * LO MÁS IMPORTANTE: Qué pasa cuando sacudes el teléfono
     */
    private void onShakeDetected() {
        // Vibrar para feedback
        vibrator.vibrate(200);

        if (currentLocation == null) {
            Toast.makeText(this, "Esperando ubicación GPS...", Toast.LENGTH_SHORT).show();
            return;
        }

        // Dibujar onda de radar
        drawRadarWave(currentLocation);

        // Buscar tesoros cercanos
        checkNearbyTreasures();
    }

    /**
     * Dibujar onda expansiva de radar (efecto visual)
     */
    private void drawRadarWave(LatLng center) {
        // Crear círculo que representa la onda de radar
        CircleOptions circleOptions = new CircleOptions()
                .center(center)
                .radius(TREASURE_DETECTION_RADIUS)
                .strokeColor(Color.argb(150, 33, 150, 243))
                .strokeWidth(5)
                .fillColor(Color.argb(50, 33, 150, 243));

        Circle circle = mMap.addCircle(circleOptions);

        // Animación: hacer que desaparezca después de 1 segundo
        new android.os.Handler().postDelayed(() -> circle.remove(), 1000);
    }

    /**
     * Verificar si hay tesoros cerca y abrir cámara para validar con QR
     */
    private void checkNearbyTreasures() {
        int treasuresInRange = 0;
        Treasure closestTreasure = null;
        int closestTreasureIndex = -1;
        float closestDistance = Float.MAX_VALUE;

        // Buscar el tesoro más cercano dentro del rango
        for (int i = 0; i < treasures.size(); i++) {
            Treasure treasure = treasures.get(i);

            // Si ya fue encontrado, ignorar
            if (treasure.isFound()) continue;

            // Calcular distancia
            float distance = treasure.distanceTo(currentLocation);

            // Si está dentro del radio de detección
            if (distance <= TREASURE_DETECTION_RADIUS) {
                treasuresInRange++;
                if (distance < closestDistance) {
                    closestDistance = distance;
                    closestTreasure = treasure;
                    closestTreasureIndex = i;
                }
            }
        }

        // Si hay un tesoro en rango, abrir cámara para escanear QR
        if (closestTreasure != null && closestTreasureIndex >= 0) {
            pendingTreasureToValidate = closestTreasure;
            openBarcodeScanner();
        } else {
            // No hay tesoros cerca, dar pista de distancia
            float minDistance = Float.MAX_VALUE;
            for (Treasure treasure : treasures) {
                if (!treasure.isFound()) {
                    float dist = treasure.distanceTo(currentLocation);
                    if (dist < minDistance) {
                        minDistance = dist;
                    }
                }
            }

            if (minDistance != Float.MAX_VALUE) {
                String hint = minDistance < 100
                        ? "🔥 ¡Caliente! " + String.format("%.0f", minDistance) + "m"
                        : "❄️ Frío... " + String.format("%.0f", minDistance) + "m";
                Toast.makeText(this, hint, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "No hay tesoros cerca 😢", Toast.LENGTH_SHORT).show();
            }
        }
    }

    /**
     * Abrir la actividad de escaneo de códigos QR
     */
    private void openBarcodeScanner() {
        // Verificar permiso de cámara
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA},
                    CAMERA_PERMISSION_CODE);
            return;
        }

        // Abrir actividad de escaneo
        Intent intent = new Intent(this, BarcodeScannerActivity.class);
        startActivityForResult(intent, BARCODE_SCANNER_REQUEST_CODE);
    }

    /**
     * Procesar el resultado del escaneo de QR
     */
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == BARCODE_SCANNER_REQUEST_CODE && resultCode == RESULT_OK) {
            if (data != null && data.hasExtra("isValid")) {
                boolean isValid = data.getBooleanExtra("isValid", false);

                if (isValid && pendingTreasureToValidate != null) {
                    // ✅ Código válido - Marcar tesoro como encontrado
                    markTreasureAsFound(pendingTreasureToValidate);
                    pendingTreasureToValidate = null;
                } else {
                    // ❌ Código inválido
                    Toast.makeText(this, "❌ Clave incorrecta. Intenta de nuevo.", Toast.LENGTH_SHORT).show();
                    pendingTreasureToValidate = null;
                }
            }
        }
    }

    /**
     * Marcar un tesoro como encontrado (lógica extraída para reutilización)
     */
    private void markTreasureAsFound(Treasure treasure) {
        // Buscar el índice del tesoro por ID
        int treasureIndex = -1;
        for (int i = 0; i < treasures.size(); i++) {
            if (treasures.get(i).getId().equals(treasure.getId())) {
                treasureIndex = i;
                break;
            }
        }

        if (treasureIndex < 0) return;

        // Marcar como encontrado
        treasure.setFound(true);
        treasuresFound++;

        // Calcular distancia para mostrar en el marcador
        float distance = treasure.distanceTo(currentLocation);

        // Cambiar color del marcador a verde
        Marker marker = treasureMarkers.get(treasureIndex);
        marker.setIcon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN));
        marker.setTitle("✅ ¡Encontrado!");
        marker.setSnippet("Distancia: " + String.format("%.1f", distance) + " metros");
        marker.showInfoWindow();

        // Si era el tesoro objetivo, quitar la línea y buscar el siguiente
        if (targetTreasure != null && treasure.getId().equals(targetTreasure.getId())) {
            if (pathToTreasure != null) {
                pathToTreasure.remove();
                pathToTreasure = null;
            }
            targetTreasure = null;

            // Buscar el siguiente tesoro no encontrado
            for (Treasure nextTreasure : treasures) {
                if (!nextTreasure.isFound()) {
                    setTargetTreasure(nextTreasure);
                    Toast.makeText(this, "🎯 Siguiente objetivo establecido!", Toast.LENGTH_SHORT).show();
                    break;
                }
            }
        }

        // Actualizar puntuación
        updateScore();

        // Vibración de éxito (patrón especial)
        vibrator.vibrate(new long[]{0, 100, 100, 100}, -1);

        Toast.makeText(this, "🎉 ¡Tesoro encontrado!", Toast.LENGTH_SHORT).show();

        // Si encontramos todos
        if (treasuresFound == treasures.size()) {
            tvInstruction.setText("🏆 ¡FELICIDADES! Encontraste todos los tesoros");
        }
    }

    /**
     * Actualizar la puntuación en pantalla
     */
    private void updateScore() {
        tvScore.setText("Tesoros encontrados: " + treasuresFound + "/" + treasures.size());
    }

    /**
     * Registrar el sensor cuando la app está activa
     */
    @Override
    protected void onResume() {
        super.onResume();
        sensorManager.registerListener(shakeDetector, accelerometer, SensorManager.SENSOR_DELAY_UI);

        // Reanudar actualizaciones de ubicación
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates();
        }
    }

    /**
     * Desregistrar el sensor cuando la app está en pausa (ahorra batería)
     */
    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(shakeDetector);

        // Detener actualizaciones de ubicación para ahorrar batería
        if (locationManager != null) {
            locationManager.removeUpdates(this);
        }
    }
}