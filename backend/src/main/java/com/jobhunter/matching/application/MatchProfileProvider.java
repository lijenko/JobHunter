package com.jobhunter.matching.application;

/** Fornece o perfil efetivo do candidato para o matching. */
public interface MatchProfileProvider {
    MatchProfile current();
}
