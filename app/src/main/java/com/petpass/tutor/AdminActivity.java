package com.petpass.tutor;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.petpass.tutor.models.Petshop;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminActivity extends AppCompatActivity {

    private TextView txtRelatorio;
    private EditText edtNomeShop, edtServicosShop, edtEmailBanir;
    private AutoCompleteTextView edtEnderecoShop;
    private Spinner spnPlanoShop;
    private LinearLayout containerListaPetshops;
    private FirebaseFirestore db;
    private final String[] planos = {"SILVER", "GOLD", "PLATINUM"};

    // Coordenadas capturadas da sugestão escolhida
    private double latSelecionada = -23.6229;
    private double lngSelecionada = -46.5511;

    static class SugestaoLugar {
        String enderecoFormatado;
        double lat;
        double lng;

        SugestaoLugar(String enderecoFormatado, double lat, double lng) {
            this.enderecoFormatado = enderecoFormatado;
            this.lat = lat;
            this.lng = lng;
        }

        @Override
        public String toString() {
            return enderecoFormatado;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin);

        db = FirebaseFirestore.getInstance();

        txtRelatorio = findViewById(R.id.txtRelatorioAdmin);
        edtNomeShop = findViewById(R.id.edtNomeNovoPetshop);
        edtEnderecoShop = findViewById(R.id.edtEnderecoNovoPetshop);
        edtServicosShop = findViewById(R.id.edtServicosNovoPetshop);
        spnPlanoShop = findViewById(R.id.spnPlanoNovoPetshop);
        containerListaPetshops = findViewById(R.id.containerListaPetshopsAdmin);
        edtEmailBanir = findViewById(R.id.edtEmailBanir);

        spnPlanoShop.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, planos));

        configurarAutocompleteEndereco(edtEnderecoShop, (lat, lng) -> {
            latSelecionada = lat;
            lngSelecionada = lng;
        });

        carregarDadosPainel();

        findViewById(R.id.btnSalvarNovoPetshop).setOnClickListener(v -> cadastrarPetshop());
        findViewById(R.id.btnBanirUsuario).setOnClickListener(v -> banirUsuario());
        findViewById(R.id.btnSairAdmin).setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
    }

    interface OnLugarSelecionadoListener {
        void onSelecionado(double lat, double lng);
    }

    private void configurarAutocompleteEndereco(AutoCompleteTextView campo, OnLugarSelecionadoListener listener) {
        ArrayAdapter<SugestaoLugar> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, new ArrayList<>());
        campo.setAdapter(adapter);
        campo.setThreshold(3);

        campo.setOnItemClickListener((parent, view, position, id) -> {
            SugestaoLugar escolhido = adapter.getItem(position);
            if (escolhido != null) {
                listener.onSelecionado(escolhido.lat, escolhido.lng);
            }
        });

        Handler handler = new Handler(Looper.getMainLooper());
        final Runnable[] buscaRunnable = new Runnable[1];

        campo.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (buscaRunnable[0] != null) handler.removeCallbacks(buscaRunnable[0]);
                String query = s.toString().trim();
                if (query.length() < 3) return;

                buscaRunnable[0] = () -> buscarSugestoesOnline(query, adapter, campo);
                handler.postDelayed(buscaRunnable[0], 500); // aguarda 0.5s após digitar
            }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void buscarSugestoesOnline(String texto, ArrayAdapter<SugestaoLugar> adapter, AutoCompleteTextView campo) {
        new Thread(() -> {
            try {
                String urlStr = "https://nominatim.openstreetmap.org/search?format=json&countrycodes=br&limit=5&q="
                        + URLEncoder.encode(texto, "UTF-8");
                HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestProperty("User-Agent", "PetPassApp/1.0");
                conn.setConnectTimeout(4000);

                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
                reader.close();

                JSONArray arr = new JSONArray(sb.toString());
                List<SugestaoLugar> resultados = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    String nome = obj.getString("display_name");
                    double lat = obj.getDouble("lat");
                    double lng = obj.getDouble("lon");
                    resultados.add(new SugestaoLugar(nome, lat, lng));
                }

                runOnUiThread(() -> {
                    adapter.clear();
                    adapter.addAll(resultados);
                    adapter.notifyDataSetChanged();
                    if (!resultados.isEmpty() && campo.hasFocus()) {
                        campo.showDropDown();
                    }
                });
            } catch (Exception ignored) {}
        }).start();
    }

    private void abrirNoGoogleMaps(String nomeLoja, String endereco, double lat, double lng) {
        Uri uri;
        if (lat != 0 && lng != 0) {
            uri = Uri.parse("geo:" + lat + "," + lng + "?q=" + lat + "," + lng + "(" + Uri.encode(nomeLoja) + ")");
        } else {
            uri = Uri.parse("geo:0,0?q=" + Uri.encode(nomeLoja + ", " + endereco));
        }
        Intent mapIntent = new Intent(Intent.ACTION_VIEW, uri);
        mapIntent.setPackage("com.google.android.apps.maps");
        if (mapIntent.resolveActivity(getPackageManager()) != null) {
            startActivity(mapIntent);
        } else {
            // Fallback navegador caso não tenha o app do Maps instalado
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(endereco))));
        }
    }

    private void carregarDadosPainel() {
        carregarRelatorioGeral();
        carregarListaPetshops();
    }

    private void cadastrarPetshop() {
        String nome = edtNomeShop.getText().toString().trim();
        String endereco = edtEnderecoShop.getText().toString().trim();
        String servicosTexto = edtServicosShop.getText().toString().trim();
        String plano = spnPlanoShop.getSelectedItem().toString();

        if (nome.isEmpty() || endereco.isEmpty()) {
            Toast.makeText(this, "Preencha nome e endereço do pet shop.", Toast.LENGTH_SHORT).show();
            return;
        }

        List<String> listaServicos = converterServicos(servicosTexto);
        String id = db.collection("petshops").document().getId();

        Petshop novoShop = new Petshop();
        novoShop.setId(id);
        novoShop.setNome(nome);
        novoShop.setEndereco(endereco);
        novoShop.setPlanoMinimoExigido(plano);
        novoShop.setAtivo(true);
        novoShop.setLatitude(latSelecionada);
        novoShop.setLongitude(lngSelecionada);
        novoShop.setServicosDisponiveis(listaServicos);
        novoShop.setHorariosDisponiveis(Arrays.asList("09:00", "11:00", "14:00", "16:30"));

        db.collection("petshops").document(id).set(novoShop)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, nome + " (" + plano + ") cadastrado!", Toast.LENGTH_SHORT).show();
                    edtNomeShop.setText("");
                    edtEnderecoShop.setText("");
                    edtServicosShop.setText("");
                    carregarDadosPainel();
                });
    }

    private void carregarListaPetshops() {
        db.collection("petshops").get().addOnSuccessListener(snap -> {
            containerListaPetshops.removeAllViews();

            for (DocumentSnapshot doc : snap) {
                Petshop shop = doc.toObject(Petshop.class);
                if (shop == null) continue;
                if (shop.getId() == null) shop.setId(doc.getId());

                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundColor(getColor(R.color.roxo_escuro_card));
                card.setPadding(36, 28, 36, 28);

                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                params.setMargins(0, 0, 0, 20);
                card.setLayoutParams(params);

                String plano = shop.getPlanoMinimoExigido() != null ? shop.getPlanoMinimoExigido() : "SILVER";
                String status = shop.isAtivo() ? "Ativo" : "Inativo";

                TextView txtTitulo = new TextView(this);
                txtTitulo.setText(shop.getNome() + "  •  [" + plano + "]");
                txtTitulo.setTextColor(getColor(R.color.dourado_claro));
                txtTitulo.setTextSize(16f);
                txtTitulo.setTypeface(null, android.graphics.Typeface.BOLD);

                TextView txtDetalhes = new TextView(this);
                txtDetalhes.setText(shop.getEndereco() + "\nStatus: " + status + " • ✎ Toque para editar");
                txtDetalhes.setTextColor(getColor(R.color.off_white));
                txtDetalhes.setTextSize(13f);
                txtDetalhes.setPadding(0, 8, 0, 12);

                TextView btnVerMapa = new TextView(this);
                btnVerMapa.setText("📍 Visualizar Pin no Google Maps");
                btnVerMapa.setTextColor(getColor(R.color.amarelo_luz));
                btnVerMapa.setTextSize(13f);
                btnVerMapa.setTypeface(null, android.graphics.Typeface.BOLD);
                btnVerMapa.setOnClickListener(v ->
                        abrirNoGoogleMaps(shop.getNome(), shop.getEndereco(), shop.getLatitude(), shop.getLongitude()));

                card.addView(txtTitulo);
                card.addView(txtDetalhes);
                card.addView(btnVerMapa);

                card.setOnClickListener(v -> abrirDialogoEdicao(shop));
                containerListaPetshops.addView(card);
            }
        });
    }

    private void abrirDialogoEdicao(Petshop shop) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 30, 50, 10);

        final double[] novaLat = {shop.getLatitude()};
        final double[] novaLng = {shop.getLongitude()};

        EditText edtNome = new EditText(this);
        edtNome.setHint("Nome do Pet Shop");
        edtNome.setText(shop.getNome());
        layout.addView(edtNome);

        AutoCompleteTextView edtEndereco = new AutoCompleteTextView(this);
        edtEndereco.setHint("Digite o endereço para sugestões...");
        edtEndereco.setText(shop.getEndereco());
        configurarAutocompleteEndereco(edtEndereco, (lat, lng) -> {
            novaLat[0] = lat;
            novaLng[0] = lng;
        });
        layout.addView(edtEndereco);

        Spinner spnPlano = new Spinner(this);
        spnPlano.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, planos));
        for (int i = 0; i < planos.length; i++) {
            if (planos[i].equalsIgnoreCase(shop.getPlanoMinimoExigido())) {
                spnPlano.setSelection(i);
                break;
            }
        }
        layout.addView(spnPlano);

        EditText edtServicos = new EditText(this);
        edtServicos.setHint("Serviços (separados por vírgula)");
        if (shop.getServicosDisponiveis() != null) {
            edtServicos.setText(TextUtils.join(", ", shop.getServicosDisponiveis()));
        }
        layout.addView(edtServicos);

        CheckBox chkAtivo = new CheckBox(this);
        chkAtivo.setText("Pet Shop Ativo no aplicativo");
        chkAtivo.setChecked(shop.isAtivo());
        layout.addView(chkAtivo);

        new AlertDialog.Builder(this)
                .setTitle("Editar Pet Shop")
                .setView(layout)
                .setPositiveButton("Salvar", (dialog, which) -> {
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("nome", edtNome.getText().toString().trim());
                    updates.put("endereco", edtEndereco.getText().toString().trim());
                    updates.put("latitude", novaLat[0]);
                    updates.put("longitude", novaLng[0]);
                    updates.put("planoMinimoExigido", spnPlano.getSelectedItem().toString());
                    updates.put("servicosDisponiveis", converterServicos(edtServicos.getText().toString().trim()));
                    updates.put("ativo", chkAtivo.isChecked());

                    db.collection("petshops").document(shop.getId()).update(updates)
                            .addOnSuccessListener(aVoid -> {
                                Toast.makeText(this, "Pet shop atualizado!", Toast.LENGTH_SHORT).show();
                                carregarDadosPainel();
                            });
                })
                .setNeutralButton("Excluir", (dialog, which) ->
                        db.collection("petshops").document(shop.getId()).delete()
                                .addOnSuccessListener(aVoid -> carregarDadosPainel()))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private List<String> converterServicos(String texto) {
        List<String> lista = new ArrayList<>();
        if (texto.isEmpty()) {
            lista.add("Banho");
            lista.add("Tosa");
        } else {
            for (String s : texto.split(",")) {
                if (!s.trim().isEmpty()) lista.add(s.trim());
            }
        }
        return lista;
    }

    private void carregarRelatorioGeral() {
        db.collection("usuarios").get().addOnSuccessListener(users ->
                db.collection("petshops").get().addOnSuccessListener(shops ->
                        db.collection("agendamentos").get().addOnSuccessListener(ags ->
                                txtRelatorio.setText(
                                        "• Usuários cadastrados: " + users.size() + "\n" +
                                                "• Pet Shops parceiros: " + shops.size() + "\n" +
                                                "• Agendamentos registrados: " + ags.size()
                                ))));
    }

    private void banirUsuario() {
        String email = edtEmailBanir.getText().toString().trim();
        if (email.isEmpty()) return;
        db.collection("usuarios").whereEqualTo("email", email).get().addOnSuccessListener(snap -> {
            for (DocumentSnapshot doc : snap) doc.getReference().update("banido", true);
            Toast.makeText(this, snap.isEmpty() ? "Não encontrado." : "Usuário banido!", Toast.LENGTH_SHORT).show();
            edtEmailBanir.setText("");
        });
    }
}