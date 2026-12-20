package com.banco.productos.aplicacion;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.banco.productos.aplicacion.puertos.FiltroProductos;
import com.banco.productos.aplicacion.puertos.Pagina;
import com.banco.productos.aplicacion.puertos.PublicadorEventos;
import com.banco.productos.aplicacion.puertos.RepositorioProductos;
import com.banco.productos.dominio.EstadoProducto;
import com.banco.productos.dominio.Producto;
import com.banco.productos.dominio.excepciones.ProductoNoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Los pasos de cada operación del catálogo. Las reglas están en {@link Producto}. */
@Service
public class ServicioProductos {

    private final RepositorioProductos repositorio;
    private final PublicadorEventos eventos;

    public ServicioProductos(RepositorioProductos repositorio, PublicadorEventos eventos) {
        this.repositorio = repositorio;
        this.eventos = eventos;
    }

    @Transactional
    public Producto registrar(String codigo, DatosProducto datos, EstadoProducto estado) {
        Producto producto = Producto.registrar(codigo, datos.nombre(), datos.tipo(), datos.descripcion(),
                datos.tasaInteresAnual(), datos.montoMinimoApertura(), datos.moneda(), estado, ahora());
        return repositorio.registrar(producto);
    }

    @Transactional(readOnly = true)
    public Producto consultar(String codigo) {
        return buscar(codigo);
    }

    /** Si no se pide un estado, solo aparecen los activos: un producto inactivo no se muestra a los clientes. */
    @Transactional(readOnly = true)
    public Pagina<Producto> listar(FiltroProductos filtro, int numero, int tamano) {
        FiltroProductos conEstado = filtro.estado() != null ? filtro
                : new FiltroProductos(filtro.tipo(), EstadoProducto.ACTIVO, filtro.tasaMin(), filtro.tasaMax());
        return repositorio.listar(conEstado, numero, tamano);
    }

    /** Leer y guardar van en la misma transacción: así se detecta si otra persona cambió el producto en medio. */
    @Transactional
    public Producto actualizar(String codigo, DatosProducto datos) {
        Producto actualizado = buscar(codigo).actualizar(datos.nombre(), datos.tipo(), datos.descripcion(),
                datos.tasaInteresAnual(), datos.montoMinimoApertura(), datos.moneda(), ahora());
        return repositorio.actualizar(actualizado);
    }

    /** Guardar y avisar van juntos: si el evento no sale, el cambio se deshace y el producto sigue activo. */
    @Transactional
    public void desactivar(String codigo) {
        Producto producto = buscar(codigo);
        if (producto.estaActivo()) {
            Producto inactivo = producto.desactivar(ahora());
            repositorio.actualizar(inactivo);
            eventos.productoDesactivado(codigo, inactivo.actualizadoEn());
        }
    }

    private Producto buscar(String codigo) {
        return repositorio.buscarPorCodigo(codigo).orElseThrow(() -> new ProductoNoEncontradoException(codigo));
    }

    /** PostgreSQL guarda microsegundos. Se recorta aquí para devolver lo mismo que queda guardado. */
    private static Instant ahora() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
