import { Box, Chip, Typography } from "@mui/material";
import { ACCIONES_HISTORIAL, etiquetaCampo, valorHistorial } from "../bienes/historial";
import { formatoFechaHora } from "../utils/formato";

/** Línea de tiempo del historial de un bien (alta, ediciones campo por campo, bajas y traspasos). */
export default function ListaHistorial({ tipo, eventos }) {
    return (
        <>
        {eventos.length === 0 && (
            <Typography variant="body2" color="text.secondary">Sin movimientos registrados.</Typography>
        )}
        {eventos.map((h) => {
            const accion = ACCIONES_HISTORIAL[h.accion] ?? { label: h.accion, color: "default" };
            return (
                <Box
                    key={h.id}
                    sx={{ borderLeft: "3px solid", borderColor: `${accion.color}.main`, pl: 1.5, py: 0.5, mb: 1.5 }}
                >
                    <Box sx={{ display: "flex", alignItems: "center", gap: 1, flexWrap: "wrap" }}>
                        <Chip size="small" color={accion.color} label={accion.label} sx={{ fontWeight: 700 }} />
                        <Typography variant="body2" sx={{ fontWeight: 600 }}>
                            {h.usuario?.nombreCompleto ?? "Usuario no registrado"}
                        </Typography>
                        <Typography variant="caption" color="text.secondary">
                            {formatoFechaHora(h.fecha)}
                        </Typography>
                    </Box>
                    {h.descripcion && h.accion !== "ALTA" && (
                        <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
                            {h.descripcion}
                        </Typography>
                    )}
                    {h.cambios.map((c) => (
                        <Typography key={c.campo} variant="body2" sx={{ mt: 0.5, wordBreak: "break-word" }}>
                            <strong>{etiquetaCampo(tipo, c.campo)}:</strong>{" "}
                            <Box component="span" sx={{ color: "text.secondary", textDecoration: "line-through" }}>
                                {valorHistorial(tipo, c.campo, c.anterior)}
                            </Box>{" "}
                            → {valorHistorial(tipo, c.campo, c.nuevo)}
                        </Typography>
                    ))}
                </Box>
            );
        })}
        </>
    );
}
