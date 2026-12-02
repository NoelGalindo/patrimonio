import { useState } from "react";
import {
    Alert,
    Box,
    Button,
    Dialog,
    DialogActions,
    DialogContent,
    DialogTitle,
    Divider,
    Grid,
    LinearProgress,
    Typography,
} from "@mui/material";
import useFetch from "../hooks/useFetch";
import useEsMovil from "../hooks/useEsMovil";
import { etiquetaCampo, valorHistorial } from "../bienes/historial";
import { formatoFechaHora } from "../utils/formato";
import ListaHistorial from "./ListaHistorial";
import TablaResponsiva from "./TablaResponsiva";

// Tipo de bien del backend -> clave del frontend (tiposBien.js)
const TIPO = { MUEBLE: "muebles", INMUEBLE: "inmuebles", VEHICULO: "vehiculos" };
const ETIQUETA_TIPO = { MUEBLE: "Bien mueble", INMUEBLE: "Bien inmueble", VEHICULO: "Vehículo" };

/** Bitácora de bienes eliminados definitivamente (solo ADMINISTRADOR). */
export default function BienesEliminados() {
    const { data, error, cargando } = useFetch("/admin/bienes-eliminados");
    const [detalle, setDetalle] = useState(null);

    return (
        <>
            <Alert severity="info">
                Registros borrados definitivamente por el administrador. Se conservan la justificación, quién y cuándo los
                eliminó, sus datos al momento de eliminarlos y su historial.
            </Alert>
            {error && <Alert severity="error">{error.message}</Alert>}
            <TablaResponsiva
                cargando={cargando}
                filas={data ?? []}
                onClickFila={setDetalle}
                textoVacio="No se ha eliminado ningún bien."
                colorEncabezado="rgba(228, 0, 70, 0.03)"
                columnas={[
                    { id: "identificador", label: "No. inventario / expediente", render: (e) => e.identificador, principal: true },
                    { id: "descripcion", label: "Descripción", render: (e) => e.descripcion, secundaria: true },
                    { id: "tipo", label: "Tipo", render: (e) => ETIQUETA_TIPO[e.tipoBien] },
                    { id: "area", label: "Área", render: (e) => e.area, soloEscritorio: true },
                    {
                        id: "eliminado",
                        label: "Eliminado",
                        render: (e) => (
                            <>
                                {formatoFechaHora(e.eliminadoEn)}
                                <Typography variant="caption" color="text.secondary" sx={{ display: "block" }}>
                                    {e.eliminadoPor?.nombreCompleto}
                                </Typography>
                            </>
                        ),
                    },
                    {
                        id: "justificacion",
                        label: "Justificación",
                        render: (e) => (
                            <Typography variant="body2" sx={{ maxWidth: 320, whiteSpace: "normal" }}>
                                {e.justificacion}
                            </Typography>
                        ),
                    },
                ]}
            />
            {detalle && <DetalleEliminado registro={detalle} onClose={() => setDetalle(null)} />}
        </>
    );
}

function DetalleEliminado({ registro, onClose }) {
    const esMovil = useEsMovil();
    const tipo = TIPO[registro.tipoBien];
    const { data: historial, cargando } = useFetch(`/admin/bienes-eliminados/${registro.id}/historial`);
    const datos = registro.datos.filter((d) => d.valor !== null && d.valor !== "");

    return (
        <Dialog open onClose={onClose} maxWidth="md" fullWidth fullScreen={esMovil}>
            <DialogTitle>
                <Typography variant="caption" color="text.secondary" sx={{ textTransform: "uppercase" }}>
                    {ETIQUETA_TIPO[registro.tipoBien]} eliminado · {registro.identificador}
                </Typography>
                <Typography variant="h6" sx={{ fontWeight: 800 }}>
                    {registro.descripcion}
                </Typography>
            </DialogTitle>
            <DialogContent dividers>
                <Alert severity="error" sx={{ mb: 2 }}>
                    <strong>Eliminado por {registro.eliminadoPor?.nombreCompleto}</strong> · {formatoFechaHora(registro.eliminadoEn)}
                    <br />
                    <strong>Justificación:</strong> {registro.justificacion}
                </Alert>
                <Typography variant="body2" sx={{ mb: 2 }}>
                    <strong>Capturado por:</strong> {registro.creadoPor?.nombreCompleto ?? "Sin registro"} ·{" "}
                    {formatoFechaHora(registro.creadoEn)}
                </Typography>

                <Typography variant="subtitle2" sx={{ fontWeight: 700, color: "primary.main", mb: 1.5 }}>
                    Datos al momento de eliminarlo
                </Typography>
                <Grid container spacing={1.5}>
                    {datos.map((d) => (
                        <Grid key={d.campo} size={{ xs: 12, sm: 6, md: 4 }}>
                            <Typography variant="caption" color="text.secondary" sx={{ display: "block" }}>
                                {etiquetaCampo(tipo, d.campo)}
                            </Typography>
                            <Typography variant="body2" sx={{ fontWeight: 600, wordBreak: "break-word" }}>
                                {valorHistorial(tipo, d.campo, d.valor)}
                            </Typography>
                        </Grid>
                    ))}
                </Grid>

                <Divider sx={{ my: 2 }} />
                <Typography variant="subtitle2" sx={{ fontWeight: 700, color: "primary.main", mb: 1.5 }}>
                    Historial antes de eliminarse
                </Typography>
                {cargando && <LinearProgress />}
                {historial && (
                    <Box>
                        <ListaHistorial tipo={tipo} eventos={historial} />
                    </Box>
                )}
            </DialogContent>
            <DialogActions sx={{ px: 3, py: 1.5 }}>
                <Button onClick={onClose}>Cerrar</Button>
            </DialogActions>
        </Dialog>
    );
}
