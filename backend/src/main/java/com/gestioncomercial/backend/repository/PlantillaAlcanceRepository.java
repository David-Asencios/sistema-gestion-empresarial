package com.gestioncomercial.backend.repository;

import com.gestioncomercial.backend.entity.PlantillaAlcance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlantillaAlcanceRepository extends JpaRepository<PlantillaAlcance, Long> {
    List<PlantillaAlcance> findAllByOrderByNombreAscIdAsc();
}
