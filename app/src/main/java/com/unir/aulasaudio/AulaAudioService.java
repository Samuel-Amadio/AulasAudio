package com.unir.aulasaudio;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

public class AulaAudioService extends Service {

    public static final String ACAO_INICIAR = "com.unir.ACAO_INICIAR_AULA";
    public static final String ACAO_ENCERRAR = "com.unir.ACAO_ENCERRAR_AULA";
    public static final String ACAO_CONCLUIDA = "com.unir.ACAO_AULA_CONCLUIDA";

    public static final String EXTRA_TITULO_AULA = "extra_titulo_aula";
    public static final String EXTRA_RAW_RES_ID = "extra_raw_res_id";
    private static volatile AulaAudioService instanciaAtiva = null;
    private static final String CANAL_ID = "canal_aulas_audio";
    private static final int NOTIFICACAO_ID = 1001;

    private static volatile boolean reproduzindoAtivo = false;
    private static volatile String tituloAulaAtiva = null;
    private static volatile int duracaoAtualMs = 0;
    private static volatile int posicaoAtualMs = 0;

    private MediaPlayer mediaPlayer;

    public static boolean isReproduzindoAtivo() {
        return reproduzindoAtivo;
    }

    public static String getTituloAulaAtiva() {
        return tituloAulaAtiva;
    }

    public static int getDuracaoAtualMs() {
        return duracaoAtualMs;
    }

    public static int getPosicaoAtualMs() {
        AulaAudioService service = instanciaAtiva;
        if (service != null && service.mediaPlayer != null && reproduzindoAtivo) {
            try {
                posicaoAtualMs = service.mediaPlayer.getCurrentPosition();
            } catch (IllegalStateException ignored) {
            }
        }
        return posicaoAtualMs;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instanciaAtiva = this;
        criarCanalNotificacao();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            return START_NOT_STICKY;
        }

        String acao = intent.getAction();
        if (ACAO_ENCERRAR.equals(acao)) {
            pararReproducaoEEncerrarServico(false);
            return START_NOT_STICKY;
        }

        if (ACAO_INICIAR.equals(acao)) {
            String titulo = intent.getStringExtra(EXTRA_TITULO_AULA);
            int rawResId = intent.getIntExtra(EXTRA_RAW_RES_ID, -1);

            if (titulo == null || rawResId == -1) {
                pararReproducaoEEncerrarServico(false);
                return START_NOT_STICKY;
            }

            if (reproduzindoAtivo && titulo.equals(tituloAulaAtiva) && mediaPlayer != null && mediaPlayer.isPlaying()) {
                exibirNotificacaoPrimeiroPlano(titulo);
                return START_STICKY;
            }

            iniciarNovaReproducao(titulo, rawResId);
            return START_STICKY;
        }

        return START_NOT_STICKY;
    }

    private void iniciarNovaReproducao(String titulo, int rawResId) {
        liberarMediaPlayer();

        mediaPlayer = MediaPlayer.create(this, rawResId);
        if (mediaPlayer == null) {
            pararReproducaoEEncerrarServico(false);
            return;
        }

        tituloAulaAtiva = titulo;
        duracaoAtualMs = Math.max(mediaPlayer.getDuration(), 0);
        posicaoAtualMs = 0;
        reproduzindoAtivo = true;

        exibirNotificacaoPrimeiroPlano(titulo);

        mediaPlayer.setOnCompletionListener(mp -> pararReproducaoEEncerrarServico(true));
        mediaPlayer.start();
    }

    private void exibirNotificacaoPrimeiroPlano(String tituloAula) {
        Intent intentAbrirApp = new Intent(this, MainActivity.class);
        intentAbrirApp.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        int flagsPendingIntent = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flagsPendingIntent |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intentAbrirApp,
                flagsPendingIntent
        );

        Notification notification = new NotificationCompat.Builder(this, CANAL_ID)
                .setContentTitle("Aulas em áudio")
                .setContentText("Reproduzindo: " + tituloAula)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                    NOTIFICACAO_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            );
        } else {
            startForeground(NOTIFICACAO_ID, notification);
        }
    }

    private void pararReproducaoEEncerrarServico(boolean concluidaAutomaticamente) {
        reproduzindoAtivo = false;
        tituloAulaAtiva = null;
        duracaoAtualMs = 0;
        posicaoAtualMs = 0;

        liberarMediaPlayer();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }

        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(NOTIFICACAO_ID);
        }

        if (concluidaAutomaticamente) {
            Intent intentConcluida = new Intent(ACAO_CONCLUIDA);
            intentConcluida.setPackage(getPackageName());
            sendBroadcast(intentConcluida);
        }

        stopSelf();
    }

    private void liberarMediaPlayer() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (IllegalStateException ignored) {
            }
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }

    private void criarCanalNotificacao() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel canal = new NotificationChannel(
                    CANAL_ID,
                    "Reprodução de Aulas",
                    NotificationManager.IMPORTANCE_LOW
            );
            canal.setDescription("Exibe a aula em áudio em reprodução");

            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(canal);
            }
        }
    }

    @Override
    public void onDestroy() {
        reproduzindoAtivo = false;
        tituloAulaAtiva = null;
        duracaoAtualMs = 0;
        posicaoAtualMs = 0;
        instanciaAtiva = null;
        liberarMediaPlayer();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}