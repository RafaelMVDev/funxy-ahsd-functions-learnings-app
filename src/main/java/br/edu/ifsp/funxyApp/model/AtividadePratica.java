package br.edu.ifsp.funxyApp.model;

import jakarta.persistence.*;
@Entity
@Table(name = "Atividades_pratica")
public class AtividadePratica extends Atividades {

    @Column(name = "media_movimentos")
    private Integer mediaMovimentos;

    @Column(name = "colisoes_malha")
    private String colisoesMalha;

    public AtividadePratica() {}

    public Integer getMediaMovimentos() {
        return mediaMovimentos;
    }

    public void setMediaMovimentos(Integer mediaMovimentos) {
        this.mediaMovimentos = mediaMovimentos;
    }

    public String getColisoesMalha() {
        return colisoesMalha;
    }

    public void setColisoesMalhas(String colisoes) {
        this.colisoesMalha = colisoes;
    }

}