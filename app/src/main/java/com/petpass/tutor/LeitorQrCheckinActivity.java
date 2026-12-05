package com.petpass.tutor;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import java.util.HashMap;
import java.util.Map;

public class LeitorQrCheckinActivity extends AppCompatActivity {

    private String agendamentoId, petId, uid;
    private FirebaseFirestore db;

    // Launcher do leitor ZXing
    private final ActivityResultLauncher<ScanOptions> barcodeLauncher = registerForActivityResult(
            new ScanContract(),
            result -> {
                if (result.getContents() != null) {
                    validarCheckinNoBanco(result.getContents());
                } else {
                    Toast.makeText(this, "Leitura cancelada.", Toast.LENGTH_SHORT).show();
                }
            });

    // Launcher para pedir permissão de câmera ao usuário
    private final ActivityResultLauncher<String> requestCameraPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> {
                if (isGranted) {
                    iniciarScannerCamera();
                } else {
                    Toast.makeText(this, "Permissão de câmera negada. Ative nas configurações do app.", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_leitor_qr);

        db = FirebaseFirestore.getInstance();
        uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        agendamentoId = getIntent().getStringExtra("AGENDAMENTO_ID");
        petId = getIntent().getStringExtra("PET_ID");

        Button btnCamera = findViewById(R.id.btnAbrirCameraQr);
        EditText edtManual = findViewById(R.id.edtCodigoManualQr);
        Button btnManual = findViewById(R.id.btnValidarCodigoManual);

        btnCamera.setOnClickListener(v -> verificarPermissaoEAbrirCamera());

        btnManual.setOnClickListener(v -> {
            String codigo = edtManual.getText().toString().trim();
            if (!codigo.isEmpty()) {
                validarCheckinNoBanco(codigo);
            } else {
                Toast.makeText(this, "Digite o código do painel.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void verificarPermissaoEAbrirCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            iniciarScannerCamera();
        } else {
            requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void iniciarScannerCamera() {
        try {
            ScanOptions options = new ScanOptions();
            options.setPrompt("Aponte para o QR Code do Pet Shop");
            options.setBeepEnabled(true);
            options.setOrientationLocked(false);
            options.setCaptureActivity(com.journeyapps.barcodescanner.CaptureActivity.class);
            barcodeLauncher.launch(options);
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao abrir câmera: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void validarCheckinNoBanco(String conteudoQrLido) {
        if (agendamentoId == null || agendamentoId.isEmpty()) {
            Toast.makeText(this, "Erro: Nenhum agendamento ativo vinculado.", Toast.LENGTH_LONG).show();
            return;
        }

        Map<String, Object> dadosCheckin = new HashMap<>();
        dadosCheckin.put("status", "CONCLUIDO");
        dadosCheckin.put("qrValidado", conteudoQrLido);
        dadosCheckin.put("checkinTimestamp", System.currentTimeMillis());

        db.collection("agendamentos").document(agendamentoId)
                .update(dadosCheckin)
                .addOnSuccessListener(aVoid -> {
                    if (petId != null && !petId.isEmpty()) {
                        db.collection("usuarios").document(uid).collection("pets").document(petId)
                                .update("checkinsRealizados", FieldValue.increment(1))
                                .addOnSuccessListener(unused -> {
                                    Toast.makeText(this, "Check-in concluído! Serviço liberado.", Toast.LENGTH_LONG).show();
                                    finish();
                                });
                    } else {
                        Toast.makeText(this, "Check-in concluído!", Toast.LENGTH_LONG).show();
                        finish();
                    }
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Erro ao validar QR Code: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
        db.collection("agendamentos").document(agendamentoId)
                .update(dadosCheckin)
                .addOnSuccessListener(aVoid -> {
                    if (petId != null && !petId.isEmpty()) {
                        db.collection("usuarios").document(uid).collection("pets").document(petId)
                                .update("checkinsRealizados", FieldValue.increment(1));
                    }
                    Toast.makeText(this, "Check-in concluído! Serviço liberado.", Toast.LENGTH_LONG).show();
                    finish();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Erro ao validar QR Code: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }
}