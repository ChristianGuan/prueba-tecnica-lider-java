package com.banco.productos.infraestructura.persistencia;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Spring Data escribe la implementación: del nombre del método deduce el SQL. */
interface ProductoJpaRepository
        extends JpaRepository<ProductoEntidad, Long>, JpaSpecificationExecutor<ProductoEntidad> {

    Optional<ProductoEntidad> findByCodigo(String codigo);
}
