package com.example.trabalhocalculo3.activities;

import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.os.Bundle;

import android.provider.OpenableColumns;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.Color;
import android.graphics.Typeface;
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

import java.io.File;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.example.trabalhocalculo3.graphics.GraphSurfaceView;
import com.example.trabalhocalculo3.util.ResultFormatter;
import com.example.trabalhocalculo3.util.StlFilePicker;
import com.example.trabalhocalculo3.util.Unit;
import com.example.trabalhocalculo3.util.UnitSelectionDialog;
import com.google.ar.core.ArCoreApk;


public class MainActivity extends AppCompatActivity {

    private Toolbar toolbar;
    private TextView txtDensityLabel;
    private TextView txtResults;
    private TextView txtTensor, txtTensorTitle, txtTensorInfo;

    // Cores usadas para identificar os eixos (convenção X vermelho, Y verde, Z azul).
    private static final int[] AXIS_COLORS = {
            Color.parseColor("#D32F2F"), Color.parseColor("#388E3C"), Color.parseColor("#1976D2")
    };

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
    // Abre a tela de erro; se o usuário tocar em "Selecionar outro modelo", reabre o seletor de arquivos.
    private final ActivityResultLauncher<Intent> importErrorLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK) {
                    openStlLauncher.launch(new String[]{"model/stl", "application/octet-stream", "*/*"});
                }
            });
    private Spinner spinner;
    private Unit modelUnit = Unit.MILLIMETER; // unidade utilizada pelo modelo; informado pelo usuário
    private Unit displayUnit = Unit.MILLIMETER; // unidade mostrada; pode ser alterada pelo usuário
    private GraphSurfaceView graphView;
    private CheckBox chkShowCenterOfMass;
    private CalculationResult currentResult = new CalculationResult();
    private static final long MAX_STL_BYTES = 100L * 1024L * 1024L;   // 100 MB

    // Monta a tela da calculadora: liga os componentes do layout, os botões de informação, a importação de STL,
    // os controles de densidade e unidade e as opções de visualização.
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
        txtTensor = findViewById(R.id.txtTensor);
        txtTensorTitle = findViewById(R.id.txtTensorTitle);
        txtTensorInfo = findViewById(R.id.txtTensorInfo);
        spinner = findViewById(R.id.spinner);
        chkShowCenterOfMass = findViewById(R.id.checkBoxCenterOfMass);
        toolbar = findViewById(R.id.toolbar);

        // Informações sobre importação
        findViewById(R.id.infoStl).setOnClickListener(v ->
                showInfo("Importação STL",
                        "O STL (Standard Triangle Language) é o formato mais usado para modelos 3D em CAD e impressão 3D. Ele descreve " +
                                "a superfície da peça como uma malha de triângulos.\n\n" +
                                "Toque em \"Importar objeto 3D\" e escolha um arquivo .stl do aparelho. Depois da leitura, o modelo aparece " +
                                "no visualizador e os resultados são calculados automaticamente."
                )
        );

        // Informações sobre unidade de medida
        findViewById(R.id.infoUnit).setOnClickListener(v ->
                showInfo("Unidade de medida",
                        "Define como as dimensões do modelo 3D serão interpretadas nos cálculos, bem como a escala dos resultados de volume," +
                        " coodernadas do centro de massa e do tensor de inércia.\n\n"
                )
        );

        // Informações sobre densidade
        findViewById(R.id.infoDensity).setOnClickListener(v ->
                showInfo("Densidade",
                        "Indica quanta massa por unidade de volume de material.\n\n" +
                                "Ajuste o controle conforme o material da peça."
                )
        );

        //Informções sobre Centro de massa

        findViewById(R.id.infoCenterOfMass).setOnClickListener(v ->
            showInfo(
                    "Centro de massa",
                    "Ponto imaginário que representa como a massa está distribuída em um objeto. Pode ser entendido como seu ponto de equilíbrio. \n\n" +
                            "Em objetos irregulares, esse ponto pode não coincidir com o centro geométrico."
            )
        );

        // Informações sobre os resultados
        findViewById(R.id.infoResults).setOnClickListener(v ->
                showInfo("Resultados dos cálculos",
                        "Volume: espaço ocupado pelo objeto. Calculado a partir da malha triangular do modelo\n\n" +
                                "Massa: quantidade de matéria calculada a partir do volume e da densidade. O cálculo considera a peça totalmente maciça\n\n" +
                                "Centro de massa: ponto de equilíbrio da peça, nas coordenadas do arquivo."
                )
        );

        // Informações sobre o tensor de inércia
        findViewById(R.id.infoTensor).setOnClickListener(v ->
                showInfo("Tensor de inércia",
                        "Matriz 3×3 que descreve como a massa está distribuída em relação aos eixos X, Y e Z, "
                                + "todos passando pelo centro de massa. Cada linha e cada coluna corresponde a um eixo.\n\n"
                                + "Diagonal (Ixx, Iyy, Izz): momentos de inércia. Quanto maior o valor, mais difícil girar a "
                                + "peça em torno daquele eixo. Ex.: Ixx = ∭(y² + z²)ρ dV mede o quanto a massa está afastada do eixo X.\n\n"
                                + "Fora da diagonal: aparecem como −Ixy, −Ixz, −Iyz, onde Ixy = ∭xyρ dV (produtos de inércia). "
                                + "Medem a assimetria da massa em cada plano. A matriz é simétrica: o termo da linha X / coluna Y "
                                + "é igual ao da linha Y / coluna X.\n\n"
                                + "Se todos os termos fora da diagonal forem zero, X, Y e Z são os eixos principais: "
                                + "girar em torno de um deles não provoca oscilação nos outros.\n\n"
                                + "Unidade: kg·(unidade)², acompanhando a unidade de medida escolhida. "
                                + "Os eixos são os do arquivo STL (Z vertical no padrão CAD)."
                )
        );

        // Abre o seletor de arquivos
        btnImportStl.setOnClickListener(v -> StlFilePicker.pick(this, openStlLauncher));

        // Toque longo sempre reabre as orientações para selecionar arquivo
        btnImportStl.setOnLongClickListener(v -> {
            StlFilePicker.showGuide(this, openStlLauncher, false);
            return true;
        });

        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> {
            finish();
        });

        seekDensity.setProgress(500);
        seekDensity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            // Converte a posição do controle na densidade (constante ou do início do eixo) e recalcula.
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                rhoA = progressToDensity(progress);
                updateResults();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            // Atualiza a unidade de exibição escolhida e reformata os resultados.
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
            // Converte a posição do controle na densidade do fim do eixo e recalcula.
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                rhoB = progressToDensity(progress);
                updateResults();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });

        spinnerDensityMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            // Define o modo de densidade (constante ou variando em X, Y ou Z) e recalcula.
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


    // Envia a malha importada para o renderizador 3D.
    private void sendMeshToRenderer(Mesh3D mesh) {
        if (graphView == null || mesh == null) {
            return;
        }

        graphView.getRenderer().setMesh(mesh);
        graphView.requestRender();
    }

    // Recalcula massa, centro de massa, tensor e cores de densidade em segundo plano.
    // Se um novo cálculo for pedido antes de terminar, o resultado antigo é descartado.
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

    // Encerra a thread de cálculo ao fechar a tela.
    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    // Verifica se o aparelho suporta ARCore; se não suportar, mostra um aviso e fecha a tela ao confirmar.
    @Override
    protected void onResume() {
        super.onResume();
    }

    // Chamado depois que o usuário escolhe um arquivo: valida a extensão .stl e o tamanho (até 50 MB),
    // pergunta a unidade do modelo e inicia a importação.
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
            txtImportStatus.setText("Arquivo grande demais.");
            importErrorLauncher.launch(new Intent(this, ImportErrorActivity.class));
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

    // Importa o STL em segundo plano; ao terminar, atualiza a interface, envia a malha ao renderizador e dispara os cálculos.
    private void importStl(Uri uri) {
        txtImportStatus.setText("Importando STL...");
        btnImportStl.setEnabled(false);

        //Parsing fora da main thread.
        executor.execute(() -> {
            // Abre o arquivo só para descobrir o tamanho
            long fileSize = -1;
            try (AssetFileDescriptor afd = getContentResolver().openAssetFileDescriptor(uri, "r")) {
                if (afd != null) fileSize = afd.getLength();
            } catch (Exception ignored) {
            }

            // Se passar de 100 MB, abre a tela de erro e não importa
            if (fileSize > MAX_STL_BYTES) {
                runOnUiThread(() -> {
                    txtImportStatus.setText("Arquivo grande demais.");
                    btnImportStl.setEnabled(true);
                    importErrorLauncher.launch(new Intent(MainActivity.this, ImportErrorActivity.class));
                });
                return;
            }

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

    // Cria a função de densidade conforme o modo escolhido: constante (rhoA) ou linear ao longo de um eixo,
    // indo de rhoA no início até rhoB no fim da caixa delimitadora.
    private DensityFunction buildDensity() {
        if (densityAxis < 0 || bboxMin == null) return new ConstantDensity(rhoA);
        double L = bboxMax[densityAxis] - bboxMin[densityAxis];
        double[] g = new double[3];
        g[densityAxis] = (L > 0) ? (rhoB - rhoA) / L : 0;   // ∇ρ = (ρb − ρa)/L · ê
        double[] r0 = {bboxMin[0], bboxMin[1], bboxMin[2]};
        return new LinearDensity(rhoA, g[0], g[1], g[2], r0);
    }

    // Mostra ou esconde o controle de densidade máxima, a opção de mapa de cores e a legenda conforme o modo de densidade.
    private void updateDensityControls() {
        boolean linear = densityAxis >= 0;
        int v = linear ? View.VISIBLE : View.GONE;
        txtDensityMaxLabel.setVisibility(v);
        findViewById(R.id.seekDensityMax).setVisibility(v);
        if (!linear) chkShowDensity.setChecked(false);
        chkShowDensity.setVisibility(linear && currentMesh != null ? View.VISIBLE : View.GONE);
        layoutDensityLegend.setVisibility(linear && chkShowDensity.isChecked() ? View.VISIBLE : View.GONE);
    }

    // Atualiza os textos de densidade, a legenda do mapa e os resultados na unidade de exibição.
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
        txtTensorTitle.setText("Tensor de inércia (" + ResultFormatter.inertiaUnitLabel(displayUnit) + ")");
        txtTensor.setText(colorAxes(ResultFormatter.formatInertiaTensor(currentResult, modelUnit, displayUnit)));
        txtTensorInfo.setText(ResultFormatter.describeInertiaTensor(currentResult, modelUnit, displayUnit));
    }

    // Pinta os rótulos de eixo da tabela do tensor (cabeçalho e início de cada linha) com a cor do eixo.
    private CharSequence colorAxes(String table) {
        SpannableString span = new SpannableString(table);
        String[] lines = table.split("\n", -1);
        int offset = 0;
        for (int l = 0; l < lines.length; l++) {
            String line = lines[l];
            for (int a = 0; a < 3; a++) {
                char axis = "XYZ".charAt(a);
                // Linha 0: cabeçalho com X, Y, Z; demais linhas: só o rótulo no início
                int from = 0;
                int idx;
                while ((idx = line.indexOf(axis, from)) >= 0 && (l == 0 || idx < 3)) {
                    span.setSpan(new ForegroundColorSpan(AXIS_COLORS[a]), offset + idx, offset + idx + 1,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    span.setSpan(new StyleSpan(Typeface.BOLD), offset + idx, offset + idx + 1,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    from = idx + 1;
                }
            }
            offset += line.length() + 1;
        }
        return span;
    }

    // Converte a posição da SeekBar em densidade numa escala logarítmica: 500 → 1, e cada 250 passos multiplica ou divide por 10.
    private static double progressToDensity(int progress) {
        return Math.pow(10, (progress - 500) / 250.0);
    }

    // Mostra uma caixa de diálogo informativa.
    private void showInfo(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setIcon(R.mipmap.ic_launcher).setMessage(message).setPositiveButton("Ok", null).show();
    }

    // Mostra uma caixa de diálogo com um erro de importação.
    private void showImportError(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setIcon(R.mipmap.ic_launcher).setMessage(message).setPositiveButton("Ok", null).show();
    }

    // Obtém o nome do arquivo escolhido a partir da Uri (ou "arquivo", se não for possível).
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

    // Obtém o tamanho do arquivo em bytes; retorna -1 se não for possível.
    private long getFileSize(Uri uri) {

        try (AssetFileDescriptor descriptor = getContentResolver().openAssetFileDescriptor(uri, "r")) {

            return descriptor == null ? -1 : descriptor.getLength();

        } catch (Exception e) {
            return -1;
        }
    }
}
