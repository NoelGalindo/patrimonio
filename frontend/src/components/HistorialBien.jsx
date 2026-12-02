import { useState } from "react";
import { Alert, Box, Button, LinearProgress, Typography } from "@mui/material";
import HistoryIcon from "@mui/icons-material/History";
import useFetch from "../hooks/useFetch";
import ListaHistorial from "./ListaHistorial";
import { formatoFechaHora } from "../utils/formato";

/** Quién creó y modificó el bien, y su historial (se carga al pedirlo). */
export default function HistorialBien({ tipo, bien }) {
    const [abierto, setAbierto] = useState(false);
    const { data, error, cargando } = useFetch(abierto ? `/bienes/${tipo}/${bien.id}/historial` : null);

    return (
        <Box>
            <Typography variant="subtitle2" sx={{ fontWeight: 700, color: "primary.main", mb: 1 }}>
                Registro
            </Typography>
            <Typography variant="body2" sx={{ mb: 0.5 }}>
                <strong>Capturado por:</strong> {bien.creadoPor?.nombreCompleto ?? "Sin registro"} ·{" "}
                {formatoFechaHora(bien.creadoEn)}
            </Typography>
            <Typography variant="body2">
                <strong>Última modificación:</strong> {bien.actualizadoPor?.nombreCompleto ?? "Sin registro"} ·{" "}
                {formatoFechaHora(bien.actualizadoEn)}
            </Typography>

            {!abierto ? (
                <Button size="small" startIcon={<HistoryIcon />} sx={{ mt: 1.5 }} onClick={() => setAbierto(true)}>
                    Ver historial de cambios
                </Button>
            ) : (
                <Box sx={{ mt: 2 }}>
                    {cargando && <LinearProgress />}
                    {error && <Alert severity="error">{error.message}</Alert>}
                    {data && <ListaHistorial tipo={tipo} eventos={data} />}
                </Box>
            )}
        </Box>
    );
}
