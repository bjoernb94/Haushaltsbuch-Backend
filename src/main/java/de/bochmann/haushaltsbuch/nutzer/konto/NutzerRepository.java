package de.bochmann.haushaltsbuch.nutzer.konto;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface NutzerRepository extends JpaRepository<Nutzer, UUID> {

}
