package pe.elmeson.inventario.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pe.elmeson.inventario.domain.Producto;

public interface ProductoRepository
                extends JpaRepository<Producto, Long> {

        List<Producto> findAllByOrderByNombreAsc();

        @Query("""
            select p from Producto p
            join fetch p.categoria c join fetch p.unidad u
            where (:patron is null or lower(p.nombre) like :patron escape '!'
                or lower(p.codigo) like :patron escape '!')
            and (:categoriaId is null or c.id = :categoriaId)
            and (:activo is null or p.activo = :activo)
            order by lower(p.nombre), p.id
            """)
        List<Producto> buscar(@Param("patron") String patron, @Param("categoriaId") Integer categoriaId,
                @Param("activo") Boolean activo);

        boolean existsByCodigoIgnoreCase(String codigo);

        boolean existsByCodigoIgnoreCaseAndIdNot(
                        String codigo,
                        Long id);
}
