import { useRef, useState } from "react";
import { Alert, Box, Button, Chip, CircularProgress, Typography } from "@mui/material";
import PictureAsPdfIcon from "@mui/icons-material/PictureAsPdfOutlined";
import OpenInNewIcon from "@mui/icons-material/OpenInNew";
import UploadFileIcon from "@mui/icons-material/UploadFileOutlined";
import useArchivoUrl from "../hooks/useArchivoUrl";
import { bienesApi } from "../api/endpoints";
import { TIPOS_BIEN } from "../bienes/tiposBien";
import { formatoFechaHora } from "../utils/formato";
import { formatoTamano } from "../utils/imagen";
import SelectorFoto from "./SelectorFoto";

/**
 * Archivo de un bien ya registrado: la foto (muebles) o el PDF de documentación (inmuebles y
 * vehículos). Con `puedeEditar` permite subirlo o reemplazarlo en el momento.
 */
export default function ArchivoBien({ tipo, bien, puedeEditar = false, onCambio }) {
    const campo = TIPOS_BIEN[tipo].archivo;
    const [ref, setRef] = useState(bien[campo] ?? null);
    const [version, setVersion] = useState(0);
    const [subiendo, setSubiendo] = useState(false);
    const [error, setError] = useState("");

    const subir = async (archivo) => {
        setSubiendo(true);
        setError("");
        try {
            const nuevo = await bienesApi.subirArchivo(tipo, bien.id, campo, archivo);
            setRef(nuevo);
            setVersion((v) => v + 1);
            onCambio?.(nuevo);
        } catch (e) {
            setError(e.message);
        } finally {
            setSubiendo(false);
        }
    };

    if (campo === "foto") {
        return <FotoGuardada tipo={tipo} bien={bien} refFoto={ref} version={version} puedeEditar={puedeEditar} subiendo={subiendo} error={error} onElegir={subir} />;
    }
    return <PdfGuardado tipo={tipo} bien={bien} refPdf={ref} puedeEditar={puedeEditar} subiendo={subiendo} error={error} onElegir={subir} />;
}

function FotoGuardada({ tipo, bien, refFoto, version, puedeEditar, subiendo, error, onElegir }) {
    const { url, cargando } = useArchivoUrl(refFoto ? `/bienes/${tipo}/${bien.id}/foto` : null, version);
    if (puedeEditar) {
        return (
            <Box>
                <SelectorFoto archivo={null} urlActual={url} onChange={onElegir} disabled={subiendo} error={error} />
                {subiendo && <Typography variant="caption" color="text.secondary">Subiendo foto…</Typography>}
                {refFoto && <Pie refArchivo={refFoto} />}
            </Box>
        );
    }
    return (
        <Box>
            <Box
                sx={{
                    width: { xs: "100%", sm: 320 },
                    aspectRatio: "4 / 3",
                    borderRadius: 2,
                    bgcolor: "background.default",
                    display: "grid",
                    placeItems: "center",
                    overflow: "hidden",
                    border: "1px solid",
                    borderColor: "divider",
                }}
            >
                {cargando ? (
                    <CircularProgress size={28} />
                ) : url ? (
                    <Box component="img" src={url} alt={`Foto de ${bien.descripcion ?? "el bien"}`} sx={{ width: "100%", height: "100%", objectFit: "contain" }} />
                ) : (
                    <Chip label="Sin foto" size="small" />
                )}
            </Box>
            {refFoto && <Pie refArchivo={refFoto} />}
        </Box>
    );
}

function PdfGuardado({ tipo, bien, refPdf, puedeEditar, subiendo, error, onElegir }) {
    const entrada = useRef(null);
    const [abriendo, setAbriendo] = useState(false);
    const [errorAbrir, setErrorAbrir] = useState("");

    const abrir = async () => {
        setAbriendo(true);
        setErrorAbrir("");
        try {
            await bienesApi.abrirArchivo(tipo, bien.id, "documento");
        } catch (e) {
            setErrorAbrir(e.message);
        } finally {
            setAbriendo(false);
        }
    };

    return (
        <Box>
            <input
                ref={entrada}
                type="file"
                accept="application/pdf,.pdf"
                hidden
                onChange={(e) => {
                    const f = e.target.files?.[0];
                    e.target.value = "";
                    if (f) onElegir(f);
                }}
            />
            <Box sx={{ display: "flex", alignItems: "center", gap: 1.5, flexWrap: "wrap" }}>
                <PictureAsPdfIcon color={refPdf ? "error" : "disabled"} sx={{ fontSize: 36 }} />
                <Box sx={{ flexGrow: 1, minWidth: 0 }}>
                    <Typography variant="body2" sx={{ fontWeight: 600, wordBreak: "break-word" }}>
                        {refPdf ? refPdf.nombre : "Sin documentación PDF"}
                    </Typography>
                    {refPdf && (
                        <Typography variant="caption" color="text.secondary">
                            {formatoTamano(refPdf.tamanoBytes)} · {refPdf.subidoPor?.nombreCompleto ?? "—"} · {formatoFechaHora(refPdf.subidoEn)}
                        </Typography>
                    )}
                </Box>
                {refPdf && (
                    <Button size="small" startIcon={<OpenInNewIcon />} onClick={abrir} disabled={abriendo}>
                        Ver PDF
                    </Button>
                )}
                {puedeEditar && (
                    <Button
                        size="small"
                        variant={refPdf ? "outlined" : "contained"}
                        startIcon={<UploadFileIcon />}
                        onClick={() => entrada.current?.click()}
                        disabled={subiendo}
                    >
                        {subiendo ? "Subiendo…" : refPdf ? "Reemplazar PDF" : "Subir PDF"}
                    </Button>
                )}
            </Box>
            {(error || errorAbrir) && <Alert severity="error" sx={{ mt: 1 }}>{error || errorAbrir}</Alert>}
        </Box>
    );
}

function Pie({ refArchivo }) {
    return (
        <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 0.5 }}>
            Subida por {refArchivo.subidoPor?.nombreCompleto ?? "—"} · {formatoFechaHora(refArchivo.subidoEn)}
        </Typography>
    );
}
