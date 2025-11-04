package com.example.as_sensor_map_project;
import com.google.android.gms.maps.model.LatLng;


public class Treasure {
    private LatLng position;      // Posición en el mapa (latitud y longitud)
    private boolean found;         // Si ya fue encontrado o no
    private String id;             // Identificador único del tesoro
    public Treasure(LatLng position, String id) {
        this.position = position;
        this.id = id;
        this.found = false;
    }

    // Métodos getter (para obtener valores)
    public LatLng getPosition() {
        return position;
    }

    public boolean isFound() {
        return found;
    }

    public String getId() {
        return id;
    }

    // Método setter (para cambiar valores)
    public void setFound(boolean found) {
        this.found = found;
    }

    /**
     * Calcula la distancia entre el tesoro y una posición dada
     * Usa la fórmula de Haversine para calcular distancia entre dos puntos GPS
     * @param currentPosition Tu posición actual
     * @return Distancia en metros
     */
    public float distanceTo(LatLng currentPosition) {
        // Radio de la Tierra en metros
        double earthRadius = 6371000;

        // Convertir grados a radianes
        double lat1 = Math.toRadians(position.latitude);
        double lat2 = Math.toRadians(currentPosition.latitude);
        double deltaLat = Math.toRadians(currentPosition.latitude - position.latitude);
        double deltaLng = Math.toRadians(currentPosition.longitude - position.longitude);

        // Fórmula de Haversine
        double a = Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2) +
                Math.cos(lat1) * Math.cos(lat2) *
                        Math.sin(deltaLng / 2) * Math.sin(deltaLng / 2);

        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

        return (float) (earthRadius * c);  // Retorna distancia en metros
    }
}