package com.example.as_sensor_map_project;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

import java.util.concurrent.ExecutionException;

/**
 * Actividad para escanear códigos QR usando MLKit
 * Se abre cuando el usuario está cerca de un tesoro
 */
public class BarcodeScannerActivity extends AppCompatActivity {

    // Clave secreta única para validar cualquier tesoro
    private static final String TREASURE_VALIDATION_KEY = "TREASURE_KEY_2024_UNIVERSITY";

    private PreviewView previewView;
    private BarcodeScanner barcodeScanner;
    private boolean isScanning = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_barcode_scanner);

        previewView = findViewById(R.id.previewView);

        // Configurar MLKit Barcode Scanner
        BarcodeScannerOptions options = new BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build();
        barcodeScanner = BarcodeScanning.getClient(options);

        // Iniciar cámara
        startCamera();
    }

    /**
     * Iniciar la cámara y comenzar a escanear códigos
     */
    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                // Preview
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                // ImageAnalysis para escanear códigos
                ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

                imageAnalysis.setAnalyzer(ContextCompat.getMainExecutor(this),
                        imageProxy -> {
                            if (!isScanning) {
                                imageProxy.close();
                                return;
                            }
                            processImageProxy(imageProxy);
                        });

                // Seleccionar cámara trasera
                CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;

                // Enlazar todo
                Camera camera = cameraProvider.bindToLifecycle(
                        this,
                        cameraSelector,
                        preview,
                        imageAnalysis
                );

            } catch (ExecutionException | InterruptedException e) {
                Toast.makeText(this, "Error al iniciar cámara: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                finish();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    /**
     * Procesar cada frame de la cámara para detectar códigos QR
     */
    private void processImageProxy(@NonNull androidx.camera.core.ImageProxy imageProxy) {
        InputImage image = InputImage.fromMediaImage(
                imageProxy.getImage(),
                imageProxy.getImageInfo().getRotationDegrees()
        );

        barcodeScanner.process(image)
                .addOnSuccessListener(barcodes -> {
                    if (!isScanning) {
                        imageProxy.close();
                        return;
                    }

                    for (Barcode barcode : barcodes) {
                        String scannedText = barcode.getRawValue();
                        if (scannedText != null) {
                            validateBarcode(scannedText);
                            isScanning = false; // Detener escaneo después de encontrar uno
                            break;
                        }
                    }
                    imageProxy.close();
                })
                .addOnFailureListener(e -> {
                    imageProxy.close();
                });
    }

    /**
     * Validar el código escaneado contra la clave secreta
     */
    private void validateBarcode(String scannedText) {
        // Comparar con la clave secreta
        if (scannedText.equals(TREASURE_VALIDATION_KEY)) {
            // ✅ Código válido
            Intent resultIntent = new Intent();
            resultIntent.putExtra("isValid", true);
            setResult(RESULT_OK, resultIntent);
            Toast.makeText(this, "✅ Código válido! Tesoro encontrado!", Toast.LENGTH_SHORT).show();
        } else {
            // ❌ Código inválido
            Intent resultIntent = new Intent();
            resultIntent.putExtra("isValid", false);
            setResult(RESULT_OK, resultIntent);
            Toast.makeText(this, "❌ Clave incorrecta", Toast.LENGTH_SHORT).show();
        }

        // Cerrar actividad después de un breve delay para que se vea el mensaje
        new android.os.Handler().postDelayed(() -> finish(), 1500);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (barcodeScanner != null) {
            barcodeScanner.close();
        }
    }
}

