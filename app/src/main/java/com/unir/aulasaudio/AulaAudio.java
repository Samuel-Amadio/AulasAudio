package com.unir.aulasaudio;

public class AulaAudio {
    private final String id;
    private final String titulo;
    private final int rawResId;

    public AulaAudio(String id, String titulo, int rawResId) {
        this.id = id;
        this.titulo = titulo;
        this.rawResId = rawResId;
    }

    public String getId() {
        return id;
    }

    public String getTitulo() {
        return titulo;
    }

    public int getRawResId() {
        return rawResId;
    }
}