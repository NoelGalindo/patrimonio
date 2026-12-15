package com.xochitepec.patrimonio.bien.mueble;

import java.util.List;

import org.springframework.stereotype.Service;

import com.xochitepec.patrimonio.bien.BienService;
import com.xochitepec.patrimonio.archivo.ArchivoService;
import com.xochitepec.patrimonio.archivo.BienArchivo;
import com.xochitepec.patrimonio.bien.historial.HistorialService;
import com.xochitepec.patrimonio.catalogo.AreaRepository;
import com.xochitepec.patrimonio.common.ApiException;
import com.xochitepec.patrimonio.traspaso.SolicitudTraspasoRepository;
import com.xochitepec.patrimonio.depreciacion.DepreciacionService;
import com.xochitepec.patrimonio.depreciacion.TipoBienContable;
import com.xochitepec.patrimonio.security.CurrentUser;

@Service
public class BienMuebleService extends BienService<BienMueble> {

    private final SolicitudTraspasoRepository solicitudes;

    public BienMuebleService(BienMuebleRepository repo, AreaRepository areas, CurrentUser currentUser,
            DepreciacionService depreciacion, HistorialService historial,
            ArchivoService archivos, SolicitudTraspasoRepository solicitudes) {
        super(repo, areas, currentUser, depreciacion, historial, archivos);
        this.solicitudes = solicitudes;
    }

    /** Un bien que participó en un traspaso no se elimina: su vale y la solicitud dependen de él. */
    @Override
    protected void validarEliminacion(BienMueble bien) {
        if (solicitudes.bienEnTraspasos(bien.getId())) {
            throw ApiException.conflicto("El bien " + bien.getNoControlInventario()
                    + " participa en solicitudes de traspaso (su vale depende de él); no se puede eliminar");
        }
    }

    @Override
    protected String nombreRecurso() {
        return "Bien mueble";
    }

    @Override
    protected List<String> camposBusqueda() {
        return List.of("noControlInventario", "descripcion", "marca", "modelo", "serie");
    }

    @Override
    protected TipoBienContable tipoContable() {
        return TipoBienContable.MUEBLE;
    }

    @Override
    protected BienArchivo.Categoria categoriaArchivo() {
        return BienArchivo.Categoria.FOTO;
    }
}
