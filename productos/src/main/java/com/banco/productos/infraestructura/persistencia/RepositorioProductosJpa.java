package com.banco.productos.infraestructura.persistencia;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.banco.productos.aplicacion.puertos.FiltroProductos;
import com.banco.productos.aplicacion.puertos.Pagina;
import com.banco.productos.aplicacion.puertos.RepositorioProductos;
import com.banco.productos.dominio.Producto;
import com.banco.productos.dominio.excepciones.CodigoRepetidoException;
import jakarta.persistence.criteria.Predicate;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

/** Adaptador: cumple el puerto {@link RepositorioProductos} usando PostgreSQL. */
@Repository
class RepositorioProductosJpa implements RepositorioProductos {

    private static final String CODIGO_UNICO = "uk_productos_codigo";

    private final ProductoJpaRepository jpa;

    RepositorioProductosJpa(ProductoJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Producto registrar(Producto producto) {
        try {
            return jpa.saveAndFlush(ProductoEntidad.desde(producto)).aDominio();
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException causa
                    && CODIGO_UNICO.equals(causa.getConstraintName())) {
                throw new CodigoRepetidoException(producto.codigo());
            }
            throw e;
        }
    }

    @Override
    public Producto actualizar(Producto producto) {
        ProductoEntidad entidad = jpa.findByCodigo(producto.codigo()).orElseThrow();
        entidad.copiarCambios(producto);
        return jpa.saveAndFlush(entidad).aDominio();
    }

    @Override
    public Optional<Producto> buscarPorCodigo(String codigo) {
        return jpa.findByCodigo(codigo).map(ProductoEntidad::aDominio);
    }

    @Override
    public Pagina<Producto> listar(FiltroProductos filtro, int numero, int tamano) {
        Page<ProductoEntidad> pagina = jpa.findAll(queCumpla(filtro),
                PageRequest.of(numero, tamano, Sort.by("codigo")));
        List<Producto> productos = pagina.map(ProductoEntidad::aDominio).getContent();
        return new Pagina<>(productos, numero, tamano, pagina.getTotalElements());
    }

    /** Arma el WHERE solo con los filtros que llegaron. */
    private static Specification<ProductoEntidad> queCumpla(FiltroProductos filtro) {
        return (producto, consulta, criterio) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (filtro.tipo() != null) {
                condiciones.add(criterio.equal(producto.get("tipo"), filtro.tipo()));
            }
            if (filtro.estado() != null) {
                condiciones.add(criterio.equal(producto.get("estado"), filtro.estado()));
            }
            if (filtro.tasaMin() != null) {
                condiciones.add(criterio.ge(producto.get("tasaInteresAnual"), filtro.tasaMin()));
            }
            if (filtro.tasaMax() != null) {
                condiciones.add(criterio.le(producto.get("tasaInteresAnual"), filtro.tasaMax()));
            }
            return criterio.and(condiciones.toArray(Predicate[]::new));
        };
    }
}
