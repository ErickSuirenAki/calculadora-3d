package com.example.trabalhocalculo3.activities;

import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.os.Bundle;

import android.provider.OpenableColumns;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import android.net.Uri;

import com.example.trabalhocalculo3.R;
import com.example.trabalhocalculo3.graphics.DensityColorMap;
import com.example.trabalhocalculo3.mathMotor.CalculationResult;
import com.example.trabalhocalculo3.mathMotor.density.ConstantDensity;
import com.example.trabalhocalculo3.mathMotor.density.DensityFunction;
import com.example.trabalhocalculo3.mathMotor.density.LinearDensity;
import com.example.trabalhocalculo3.mathMotor.density.MassPropertiesCalculator;
import com.example.trabalhocalculo3.mesh.Mesh3D;
import com.example.trabalhocalculo3.mesh.MeshImporter;

import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.example.trabalhocalculo3.graphics.GraphSurfaceView;
import com.example.trabalhocalculo3.util.ResultFormatter;
import com.example.trabalhocalculo3.util.Unit;
import com.example.trabalhocalculo3.util.UnitSelectionDialog;
import com.google.ar.core.ArCoreApk;


public class MainActivity extends AppCompatActivity {

    private Toolbar toolbar;
    private TextView txtDensityLabel;
    private TextView txtResults;

    private double rhoA = 1.0, rhoB = 1.0;   // ρ nas extremidades mín./máx. do eixo
    private int densityAxis = -1;            // -1 = constante, 0 = X, 1 = Y, 2 = Z
    private float[] bboxMin, bboxMax;
    private final AtomicInteger calcGeneration = new AtomicInteger();

    private TextView txtDensityMaxLabel, txtLegendMin, txtLegendMax;
    private CheckBox chkShowDensity;
    private View layoutDensityLegend;

    private Button btnImportStl;
    private TextView txtImportStatus;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private Mesh3D currentMesh;
    private final ActivityResultLauncher<String[]> openStlLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::onStlSelected);
    private Spinner spinner;
    private Unit modelUnit = Unit.MILLIMETER; // unidade utilizada pelo modelo; informado pelo usuário
    private Unit displayUnit = Unit.MILLIMETER; // unidade mostrada; pode ser alterada pelo usuário
    private GraphSurfaceView graphView;
    private CheckBox chkShowCenterOfMass;
    private CalculationResult currentResult = new CalculationResult();
    private static final long MAX_STL_BYTES = 50L * 1024L * 1024L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        graphView = findViewById(R.id.graphView);

        btnImportStl = findViewById(R.id.btnImport);
        txtImportStatus = findViewById(R.id.textImportStatus);
        SeekBar seekDensity = findViewById(R.id.seekDensity);
        txtDensityLabel = findViewById(R.id.txtDensityLabel);
        txtResults = findViewById(R.id.txtResults);
        spinner = findViewById(R.id.spinner);
        chkShowCenterOfMass = findViewById(R.id.checkBoxCenterOfMass);
        toolbar = findViewById(R.id.toolbar);

        // Informações sobre unidade de medida
        findViewById(R.id.infoUnit).setOnClickListener(v ->
                showInfo("Unidade de medida",
                        "Define como as dimensões do modelo 3D serão interpretadas nos cálculos, bem como a escala dos resultados de volume," +
                        " coodernadas do centro de massa e do tensor de inércia.\n\n")
        );

        // Informações sobre densidade
        findViewById(R.id.infoDensity).setOnClickListener(v ->
                showInfo("Densidade",
                        "Indica quanta massa por unidade de volume de material.\n\n" +
                                "Ajuste o controle conforme o material da peça.")
        );

        //Informções sobre Centro de massa

        findViewById(R.id.infoCenterOfMass).setOnClickListener(v -> {
            showInfo(
                    "Centro de massa",
                    "Ponto imaginário que representa como a massa está distribuída em um objeto. Pode ser entendido como seu ponto de equilíbrio. \n\n" +
                            "Em objetos irregulares, esse ponto pode não coincidir com o centro geométrico."
            );
        });

        // Informações sobre os resultados
        findViewById(R.id.infoResults).setOnClickListener(v ->
                showInfo("Resultados dos cálculos",
                        "Volume: espaço ocupado pelo objeto. Calculado a partir da malha triangular do modelo\n\n" +
                                "Massa: quantidade de matéria calculada a partir do volume e da densidade. O cálculo considera a peça totalmente maciça\n\n" +
                                "Tensor de inércia: matriz que descreve como a massa está distribuída em relação aos eixos X, Y e Z.\n" +
                                "A diagonal(Ixx, Iyy, Izz) traz os momentos de inércia de cada eixo."


                        )
        );

        btnImportStl.setOnClickListener(v -> {
            openStlLauncher.launch(new String[]{"model/stl", "application/octet-stream", "*/*"});
        });

        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowHomeEnabled(true);
        }

        toolbar.setNavigationOnClickListener(v -> {
            finish();
        });

        seekDensity.setProgress(500);
        seekDensity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                rhoA = progressToDensity(progress);
                updateResults();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                switch(position) {
                    case 0:
                        displayUnit = Unit.MILLIMETER;
                        break;
                    case 1:
                        displayUnit = Unit.CENTIMETER;
                        break;
                    case 2:
                        displayUnit = Unit.METER;
                        break;
                }
                updateResults();
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        chkShowCenterOfMass.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (graphView != null) {
                graphView.getRenderer().setShowCenterOfMass(isChecked);
                graphView.requestRender();
            }
        });


        txtDensityMaxLabel = findViewById(R.id.txtDensityMaxLabel);
        txtLegendMin = findViewById(R.id.txtLegendMin);
        txtLegendMax = findViewById(R.id.txtLegendMax);
        chkShowDensity = findViewById(R.id.checkBoxShowDensity);
        layoutDensityLegend = findViewById(R.id.layoutDensityLegend);
        SeekBar seekDensityMax = findViewById(R.id.seekDensityMax);
        Spinner spinnerDensityMode = findViewById(R.id.spinnerDensityMode);

        seekDensityMax.setProgress(500);
        seekDensityMax.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                rhoB = progressToDensity(progress);
                updateResults();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });

        spinnerDensityMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                densityAxis = position - 1;
                updateDensityControls();
                updateResults();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        chkShowDensity.setOnCheckedChangeListener((b, isChecked) -> {
            graphView.getRenderer().setShowDensity(isChecked);
            updateDensityControls();
        });
    }


    private void sendMeshToRenderer(Mesh3D mesh) {
        if (graphView == null || mesh == null) {
            return;
        }

        graphView.getRenderer().setMesh(mesh);
        graphView.requestRender();
    }

    private void updateResults() {
        refreshLabels();
        Mesh3D mesh = currentMesh;
        if (mesh == null) return;

        DensityFunction rho = buildDensity();
        int gen = calcGeneration.incrementAndGet();

        executor.execute(() -> {
            if (gen != calcGeneration.get()) return;   // já há pedido mais recente
            CalculationResult r = MassPropertiesCalculator.compute(mesh, rho);
            float[] colors = DensityColorMap.build(mesh.getPositions(), rho);
            runOnUiThread(() -> {
                if (gen != calcGeneration.get()) return;
                currentResult = r;
                refreshLabels();
                graphView.getRenderer().setCenterOfMass(r.getRawCenterOfMass());
                graphView.getRenderer().setDensityColors(colors);
            });
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ArCoreApk.Availability availability = ArCoreApk.getInstance().checkAvailability(this);

        if (availability.isUnsupported()) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Realidade aumentada indisponível").setIcon(R.mipmap.ic_launcher)
                    .setMessage("Este dispositivo não oferece suporte aos serviços " +
                                    "necessários para executar a realidade aumentada. " +
                                    "Você ainda pode utilizar normalmente as ferramentas " +
                                    "de visualização e cálculo de modelos 3D."
                    )
                    .setPositiveButton("Ok", (dialog, which) -> finish())
                    .setOnCancelListener(dialog -> finish()).show();
            return;
        }
    }

    private void onStlSelected(Uri uri) {
        if (uri == null) {
            txtImportStatus.setText("Seleção cancelada.");
            return;
        }
        // Verifica a extensão do arquivo
        String fileName = getFileName(uri);
        if (!fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".stl")) {
            showImportError("Arquivo incompatível", "O arquivo selecionado não possui a extensão STL. Selecione um modelo no formato .stl.");
            return;
        }
        // Verifica o tamanho do arquivo
        long fileSize = getFileSize(uri);
        if (fileSize > MAX_STL_BYTES) {
            showImportError("Não foi possível carregar o modelo", "O arquivo selecionado excede o limite de 50 MB desta versão do aplicativo.");
            return;
        }

        chkShowCenterOfMass.setChecked(false);

        UnitSelectionDialog.show(this, (selectedUnit, position) -> {
            modelUnit = selectedUnit;
            displayUnit = selectedUnit;
            spinner.setSelection(position);
            importStl(uri);
        });
    }

    private void importStl(Uri uri) {
        txtImportStatus.setText("Importando STL...");
        btnImportStl.setEnabled(false);

        //Parsing fora da main thread.
        executor.execute(() -> {
            try (InputStream inputStream = getContentResolver().openInputStream(uri)) {
                if (inputStream == null) {
                    throw new Exception("Não foi possível abrir o arquivo.");

                }

                Mesh3D mesh = MeshImporter.importStl(inputStream);
                if(mesh.getPositions() == null || mesh.getNormals() == null){
                    throw new Exception("erro na importação.");
                }
                currentMesh = mesh;
                runOnUiThread(() -> {
                    txtImportStatus.setText("Importação concluída com sucesso");
                    btnImportStl.setEnabled(true);

                    float[][] bb = mesh.getBoundingBox();
                    bboxMin = bb[0];
                    bboxMax = bb[1];

                    chkShowCenterOfMass.setVisibility(View.VISIBLE);
                    findViewById(R.id.layoutCenterOfMass).setVisibility(View.VISIBLE);
                    updateDensityControls();

                    sendMeshToRenderer(mesh);   // setMesh limpa as cores antigas
                    graphView.getRenderer().setShowCenterOfMass(chkShowCenterOfMass.isChecked());

                    updateResults();            // massa, centro de massa, tensor e cores
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    txtImportStatus.setText(
                            "Falha na importação do arquivo."
                    );

                    btnImportStl.setEnabled(true);

                    showImportError(
                            "Arquivo incompatível",
                            "Não foi possível interpretar o arquivo selecionado. " +
                                    "Verifique se ele é um STL válido e se não está corrompido."
                    );
                });
            }
        });
    }

    private DensityFunction buildDensity() {
        if (densityAxis < 0 || bboxMin == null) return new ConstantDensity(rhoA);
        double L = bboxMax[densityAxis] - bboxMin[densityAxis];
        double[] g = new double[3];
        g[densityAxis] = (L > 0) ? (rhoB - rhoA) / L : 0;   // ∇ρ = (ρb − ρa)/L · ê
        double[] r0 = {bboxMin[0], bboxMin[1], bboxMin[2]};
        return new LinearDensity(rhoA, g[0], g[1], g[2], r0);
    }

    private void updateDensityControls() {
        boolean linear = densityAxis >= 0;
        int v = linear ? View.VISIBLE : View.GONE;
        txtDensityMaxLabel.setVisibility(v);
        findViewById(R.id.seekDensityMax).setVisibility(v);
        if (!linear) chkShowDensity.setChecked(false);
        chkShowDensity.setVisibility(linear && currentMesh != null ? View.VISIBLE : View.GONE);
        layoutDensityLegend.setVisibility(linear && chkShowDensity.isChecked() ? View.VISIBLE : View.GONE);
    }

    private void refreshLabels() {
        String labelA = ResultFormatter.formatDensityLabel(rhoA, modelUnit, displayUnit);
        if (densityAxis < 0) {
            txtDensityLabel.setText(labelA);
        } else {
            char e = "XYZ".charAt(densityAxis);
            txtDensityLabel.setText(labelA + " (" + e + " mín.)");
            txtDensityMaxLabel.setText(
                    ResultFormatter.formatDensityLabel(rhoB, modelUnit, displayUnit) + " (" + e + " máx.)");
            txtLegendMin.setText(e + " mín.");
            txtLegendMax.setText(e + " máx.");
        }
        txtResults.setText(ResultFormatter.formatResults(currentResult, modelUnit, displayUnit));
    }

    private static double progressToDensity(int progress) {
        return Math.pow(10, (progress - 500) / 250.0);
    }

    private void showInfo(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setIcon(R.mipmap.ic_launcher).setMessage(message).setPositiveButton("Ok", null).show();
    }

    private void showImportError(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setIcon(R.mipmap.ic_launcher).setMessage(message).setPositiveButton("Ok", null).show();
    }

    private String getFileName(Uri uri) {

        String name = uri.getLastPathSegment();

        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);

                if (index >= 0) {
                    name = cursor.getString(index);
                }
            }
        } catch (Exception ignored) {
        }
        return name == null ? "arquivo" : name;
    }

    private long getFileSize(Uri uri) {

        try (AssetFileDescriptor descriptor = getContentResolver().openAssetFileDescriptor(uri, "r")) {

            return descriptor == null ? -1 : descriptor.getLength();

        } catch (Exception e) {
            return -1;
        }
    }
}
