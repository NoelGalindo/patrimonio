package com.xochitepec.patrimonio.bien.inmueble;

import java.util.List;

import org.springframework.stereotype.Service;

import com.xochitepec.patrimonio.bien.BienService;
import com.xochitepec.patrimonio.archivo.ArchivoService;
import com.xochitepec.patrimonio.archivo.BienArchivo;
import com.xochitepec.patrimonio.bien.historial.HistorialService;
import com.xochitepec.patrimonio.catalogo.AreaRepository;
import com.xochitepec.patrimonio.depreciacion.DepreciacionService;
import com.xochitepec.patrimonio.depreciacion.TipoBienContable;
import com.xochitepec.patrimonio.security.CurrentUser;

@Service
public class BienInmuebleService extends BienService<BienInmueble> {

    public BienInmuebleService(BienInmuebleRepository repo, AreaRepository areas, CurrentUser currentUser,
            DepreciacionService depreciacion, HistorialService historial,
            ArchivoService archivos) {
        super(repo, areas, currentUser, depreciacion, historial, archivos);
    }

    @Override
    protected String nombreRecurso() {
        return "Bien inmueble";
    }

    @Override
    protected List<String> camposBusqueda() {
        return List.of("noExpediente", "denominacion", "colonia", "calle", "claveCatastral");
    }

    @Override
    protected TipoBienContable tipoContable() {
        return TipoBienContable.INMUEBLE;
    }

    @Override
    protected BienArchivo.Categoria categoriaArchivo() {
        return BienArchivo.Categoria.DOCUMENTO;
    }
}
