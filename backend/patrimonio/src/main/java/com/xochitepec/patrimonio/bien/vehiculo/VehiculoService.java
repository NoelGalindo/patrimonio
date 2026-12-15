package com.xochitepec.patrimonio.bien.vehiculo;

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
public class VehiculoService extends BienService<Vehiculo> {

    public VehiculoService(VehiculoRepository repo, AreaRepository areas, CurrentUser currentUser,
            DepreciacionService depreciacion, HistorialService historial,
            ArchivoService archivos) {
        super(repo, areas, currentUser, depreciacion, historial, archivos);
    }

    @Override
    protected String nombreRecurso() {
        return "Vehículo";
    }

    @Override
    protected List<String> camposBusqueda() {
        return List.of("noInventario", "noEconomico", "marca", "version", "placas", "noSerie");
    }

    @Override
    protected TipoBienContable tipoContable() {
        return TipoBienContable.VEHICULO;
    }

    @Override
    protected BienArchivo.Categoria categoriaArchivo() {
        return BienArchivo.Categoria.DOCUMENTO;
    }
}
