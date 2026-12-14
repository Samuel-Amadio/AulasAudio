package com.unir.aulasaudio;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final long INTERVALO_ATUALIZACAO_MS = 500L;

    private LinearLayout layoutSelecao;
    private LinearLayout layoutReproducao;
    private RadioGroup radioGroupAulas;
    private RadioButton radioAula1;
    private RadioButton radioAula2;
    private Button buttonReproduzir;
    private Button buttonEncerrar;
    private TextView textTituloAulaAtual;
    private TextView textTempoProgresso;
    private ProgressBar progressBarAula;

    private AulaAudio aula1;
    private AulaAudio aula2;

    private final Handler handlerProgresso = new Handler(Looper.getMainLooper());
    private final Runnable runnableProgresso = new Runnable() {
        @Override
        public void run() {
            atualizarInterfaceProgresso();
            if (AulaAudioService.isReproduzindoAtivo()) {
                handlerProgresso.postDelayed(this, INTERVALO_ATUALIZACAO_MS);
            }
        }
    };

    private final BroadcastReceiver conclusaoReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && AulaAudioService.ACAO_CONCLUIDA.equals(intent.getAction())) {
                exibirModoSelecao();
            }
        }
    };

    private final ActivityResultLauncher<String> notificacaoPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        layoutSelecao = findViewById(R.id.layoutSelecao);
        layoutReproducao = findViewById(R.id.layoutReproducao);
        radioGroupAulas = findViewById(R.id.radioGroupAulas);
        radioAula1 = findViewById(R.id.radioAula1);
        radioAula2 = findViewById(R.id.radioAula2);
        buttonReproduzir = findViewById(R.id.buttonReproduzir);
        buttonEncerrar = findViewById(R.id.buttonEncerrar);
        textTituloAulaAtual = findViewById(R.id.textTituloAulaAtual);
        textTempoProgresso = findViewById(R.id.textTempoProgresso);
        progressBarAula = findViewById(R.id.progressBarAula);

        aula1 = new AulaAudio("aula_1", "O que é um Service?", R.raw.como_funcionam_os_broadcastreceivers_no_android);
        aula2 = new AulaAudio("aula_2", "Notificações no Android", R.raw.como_funcionam_os_services_no_android);

        configurarTitulosComDuracao();
        solicitarPermissaoNotificacaoSeNecessario();

        buttonReproduzir.setOnClickListener(v -> iniciarAulaSelecionada());
        buttonEncerrar.setOnClickListener(v -> encerrarAulaAtual());
    }

    private void configurarTitulosComDuracao() {
        long duracao1 = obterDuracaoMs(aula1.getRawResId());
        long duracao2 = obterDuracaoMs(aula2.getRawResId());

        radioAula1.setText(aula1.getTitulo() + "\n" + formatarTempo(duracao1));
        radioAula2.setText(aula2.getTitulo() + "\n" + formatarTempo(duracao2));
    }

    private long obterDuracaoMs(int rawResId) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            Uri uri = Uri.parse("android.resource://" + getPackageName() + "/" + rawResId);
            retriever.setDataSource(this, uri);
            String duracaoStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (duracaoStr != null) {
                return Long.parseLong(duracaoStr);
            }
        } catch (Exception ignored) {
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
        return 0L;
    }

    private void solicitarPermissaoNotificacaoSeNecessario() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificacaoPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private AulaAudio obterAulaSelecionada() {
        int checkedId = radioGroupAulas.getCheckedRadioButtonId();
        if (checkedId == R.id.radioAula2) {
            return aula2;
        }
        return aula1;
    }

    private void iniciarAulaSelecionada() {
        AulaAudio selecionada = obterAulaSelecionada();

        Intent serviceIntent = new Intent(this, AulaAudioService.class);
        serviceIntent.setAction(AulaAudioService.ACAO_INICIAR);
        serviceIntent.putExtra(AulaAudioService.EXTRA_TITULO_AULA, selecionada.getTitulo());
        serviceIntent.putExtra(AulaAudioService.EXTRA_RAW_RES_ID, selecionada.getRawResId());

        ContextCompat.startForegroundService(this, serviceIntent);

        exibirModoReproducao(selecionada.getTitulo(), 0, (int) obterDuracaoMs(selecionada.getRawResId()));
        iniciarLoopAtualizacao();
    }

    private void encerrarAulaAtual() {
        pararLoopAtualizacao();

        Intent serviceIntent = new Intent(this, AulaAudioService.class);
        serviceIntent.setAction(AulaAudioService.ACAO_ENCERRAR);
        startService(serviceIntent);

        exibirModoSelecao();
    }

    private void atualizarInterfaceProgresso() {
        if (!AulaAudioService.isReproduzindoAtivo()) {
            exibirModoSelecao();
            return;
        }

        String titulo = AulaAudioService.getTituloAulaAtiva();
        int posicao = AulaAudioService.getPosicaoAtualMs();
        int duracao = AulaAudioService.getDuracaoAtualMs();

        exibirModoReproducao(titulo, posicao, duracao);
    }

    private void exibirModoReproducao(String titulo, int posicaoMs, int duracaoMs) {
        layoutSelecao.setVisibility(View.GONE);
        layoutReproducao.setVisibility(View.VISIBLE);

        if (titulo != null) {
            textTituloAulaAtual.setText(titulo);
        }

        int maxSeguro = Math.max(duracaoMs, 1);
        int posSegura = Math.min(Math.max(posicaoMs, 0), maxSeguro);

        progressBarAula.setMax(maxSeguro);
        progressBarAula.setProgress(posSegura);

        textTempoProgresso.setText(formatarTempo(posSegura) + " de " + formatarTempo(duracaoMs));
    }

    private void exibirModoSelecao() {
        layoutReproducao.setVisibility(View.GONE);
        layoutSelecao.setVisibility(View.VISIBLE);
        progressBarAula.setProgress(0);
        textTempoProgresso.setText("00:00 de 00:00");
    }

    private void iniciarLoopAtualizacao() {
        handlerProgresso.removeCallbacks(runnableProgresso);
        handlerProgresso.post(runnableProgresso);
    }

    private void pararLoopAtualizacao() {
        handlerProgresso.removeCallbacks(runnableProgresso);
    }

    private String formatarTempo(long milissegundos) {
        long totalSegundos = Math.max(milissegundos, 0L) / 1000L;
        long minutos = totalSegundos / 60L;
        long segundos = totalSegundos % 60L;
        return String.format(Locale.getDefault(), "%02d:%02d", minutos, segundos);
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(AulaAudioService.ACAO_CONCLUIDA);
        ContextCompat.registerReceiver(
                this,
                conclusaoReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
        );

        if (AulaAudioService.isReproduzindoAtivo()) {
            atualizarInterfaceProgresso();
            iniciarLoopAtualizacao();
        } else {
            exibirModoSelecao();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        pararLoopAtualizacao();
        unregisterReceiver(conclusaoReceiver);
    }
}