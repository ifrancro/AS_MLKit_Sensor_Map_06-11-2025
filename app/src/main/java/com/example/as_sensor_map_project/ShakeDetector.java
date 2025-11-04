package com.example.as_sensor_map_project;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Clase que detecta cuando sacudes el teléfono
 * Usa el acelerómetro (sensor que mide movimiento en X, Y, Z)
 */
public class ShakeDetector implements SensorEventListener {

    // Umbral de fuerza para detectar sacudida (ajustable)
    private static final float SHAKE_THRESHOLD = 15.0f;

    // Tiempo mínimo entre sacudidas (para no detectar múltiples veces)
    private static final int TIME_BETWEEN_SHAKES = 1000; // 1 segundo

    private long lastShakeTime = 0;
    private OnShakeListener listener;

    /**
     * Interfaz que define qué hacer cuando detectas una sacudida
     * Quien use esta clase debe implementar onShake()
     */
    public interface OnShakeListener {
        void onShake();
    }

    /**
     * Constructor: recibe quién va a escuchar las sacudidas
     */
    public ShakeDetector(OnShakeListener listener) {
        this.listener = listener;
    }

    /**
     * Este método se llama CONSTANTEMENTE mientras el sensor está activo
     * Recibe los valores del acelerómetro (movimiento en X, Y, Z)
     */
    @Override
    public void onSensorChanged(SensorEvent event) {
        // Obtener valores de aceleración en los 3 ejes
        float x = event.values[0];  // Movimiento horizontal
        float y = event.values[1];  // Movimiento vertical
        float z = event.values[2];  // Movimiento de profundidad

        // Calcular la aceleración total (fuerza del movimiento)
        // Restamos la gravedad (9.81) para ignorar la gravedad terrestre
        float acceleration = (float) Math.sqrt(x * x + y * y + z * z) - SensorManager.GRAVITY_EARTH;

        // Si la aceleración supera el umbral, es una sacudida
        if (acceleration > SHAKE_THRESHOLD) {
            long currentTime = System.currentTimeMillis();

            // Verificar que haya pasado suficiente tiempo desde la última sacudida
            if (currentTime - lastShakeTime > TIME_BETWEEN_SHAKES) {
                lastShakeTime = currentTime;

                // Notificar que hubo una sacudida
                if (listener != null) {
                    listener.onShake();
                }
            }
        }
    }

    /**
     * Este método se llama cuando cambia la precisión del sensor
     * No lo necesitamos para este proyecto, pero debemos implementarlo
     */
    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No hacemos nada aquí
    }
}
