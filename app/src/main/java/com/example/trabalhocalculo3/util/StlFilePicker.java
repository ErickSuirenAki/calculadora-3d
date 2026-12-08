package com.example.trabalhocalculo3.util;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.CheckBox;
import android.widget.FrameLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AlertDialog;

import com.example.trabalhocalculo3.R;

// Centraliza a abertura do seletor de arquivos para modelos STL
// filtra por tipos MIME associados a STL e mostra orientações sobre os arquivos aceitos.
public final class StlFilePicker {

    // Lista de tipos conehcidos
    public static final String[] STL_MIME_TYPES = {
            "model/stl",
            "model/x.stl-binary",
            "model/x.stl-ascii",
            "application/sla",
            "application/vnd.ms-pki.stl",
            "application/octet-stream"
    };

    private static final String PREFS = "stl_picker";

    // Usuário pode pular a caixa de diálogo posteriormente
    // salvo em shared preferences
    private static final String KEY_SKIP_GUIDE = "skip_guide";

    private static final String GUIDE_MESSAGE =
            "Arquivos aceitos:\n\n" +
                    "• Formato: STL (.stl), binário ou ASCII.\n" +
                    "• Tamanho máximo: 50 MB.\n\n" +
                    "Onde encontrar?\n\n" +
                    "Arquivos exportados de programas CAD ou baixados da internet ficam na pasta Downloads. " +
                    "Use o menu ☰ do seletor para trocar de pasta ou abrir o Google Drive.\n\n";

    private StlFilePicker() {}

    // Abre o seletor filtrado. Mostra as orientações antes, a menos que o usuário tenha optado por ocultá-las.
    public static void pick(Activity activity, ActivityResultLauncher<String[]> launcher) {
        if (prefs(activity).getBoolean(KEY_SKIP_GUIDE, false)) {
            launcher.launch(STL_MIME_TYPES);
            return;
        }
        showGuide(activity, launcher, true);
    }

    // Mostra as orientações sobre arquivos aceitos e opção de abrir seletor.
    // offerSkip: exibe a caixa "Não mostrar novamente".
    public static void showGuide(Activity activity, ActivityResultLauncher<String[]> launcher, boolean offerSkip) {
        CheckBox chkSkip = new CheckBox(activity);
        chkSkip.setText("Não mostrar novamente");

        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle("Importar modelo")
                .setIcon(R.mipmap.ic_launcher)
                .setMessage(GUIDE_MESSAGE)
                .setPositiveButton("Escolher arquivo", (d, w) -> {
                    saveSkip(activity, chkSkip.isChecked());
                    launcher.launch(STL_MIME_TYPES);
                })
                .setNegativeButton("Cancelar", null);

        if (offerSkip) {
            int pad = Math.round(20 * activity.getResources().getDisplayMetrics().density);
            FrameLayout container = new FrameLayout(activity);
            container.setPadding(pad, 0, pad, 0);
            container.addView(chkSkip);
            builder.setView(container);
        }

        builder.show();
    }

    private static void saveSkip(Context context, boolean skip) {
        if (skip) prefs(context).edit().putBoolean(KEY_SKIP_GUIDE, true).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}