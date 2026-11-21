package com.gestioncomercial.backend.repository;

import com.gestioncomercial.backend.entity.PlantillaAlcance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PlantillaAlcanceRepository extends JpaRepository<PlantillaAlcance, Long> {
    List<PlantillaAlcance> findAllByOrderByNombreAscIdAsc();

    @Query("select count(p) from PlantillaAlcance p join p.servicios s where s = :id")
    long contarPorServicio(@Param("id") Long id);

    @Query("select count(p) from PlantillaAlcance p join p.productos s where s = :id")
    long contarPorProducto(@Param("id") Long id);
}
