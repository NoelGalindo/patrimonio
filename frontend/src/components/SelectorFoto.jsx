import { useRef, useState } from "react";
import { Box, Button, CircularProgress, FormHelperText, Typography } from "@mui/material";
import PhotoCameraIcon from "@mui/icons-material/PhotoCameraOutlined";
import { reducirFoto, formatoTamano } from "../utils/imagen";

/**
 * Elegir o tomar la foto de un bien (en celular abre la cámara trasera). La foto se reduce antes de
 * entregarla con `onChange(archivo)`. `urlActual` muestra la foto ya guardada mientras no se elija otra.
 */
export default function SelectorFoto({ archivo, onChange, urlActual, requerida = false, error, disabled }) {
    const entrada = useRef(null);
    const [procesando, setProcesando] = useState(false);
    const [vista, setVista] = useState(null); // { archivo, url } de la foto elegida

    const elegir = async (e) => {
        const original = e.target.files?.[0];
        e.target.value = "";
        if (!original) return;
        setProcesando(true);
        const reducida = await reducirFoto(original);
        setProcesando(false);
        if (vista) URL.revokeObjectURL(vista.url);
        setVista({ archivo: reducida, url: URL.createObjectURL(reducida) });
        onChange(reducida);
    };

    const url = archivo && vista?.archivo === archivo ? vista.url : urlActual;

    return (
        <Box>
            <input ref={entrada} type="file" accept="image/*" capture="environment" hidden onChange={elegir} />
            <Box
                sx={{
                    display: "flex",
                    flexDirection: { xs: "column", sm: "row" },
                    gap: 2,
                    alignItems: { xs: "stretch", sm: "center" },
                }}
            >
                <Box
                    sx={{
                        width: { xs: "100%", sm: 220 },
                        aspectRatio: "4 / 3",
                        borderRadius: 2,
                        border: "1px dashed",
                        borderColor: error ? "error.main" : "divider",
                        bgcolor: "background.default",
                        display: "grid",
                        placeItems: "center",
                        overflow: "hidden",
                    }}
                >
                    {procesando ? (
                        <CircularProgress size={28} />
                    ) : url ? (
                        <Box component="img" src={url} alt="Foto del bien" sx={{ width: "100%", height: "100%", objectFit: "contain" }} />
                    ) : (
                        <PhotoCameraIcon sx={{ fontSize: 48, color: "text.disabled" }} />
                    )}
                </Box>
                <Box>
                    <Button
                        variant={url ? "outlined" : "contained"}
                        startIcon={<PhotoCameraIcon />}
                        onClick={() => entrada.current?.click()}
                        disabled={disabled || procesando}
                    >
                        {url ? "Cambiar foto" : "Tomar o elegir foto"}
                    </Button>
                    <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 1 }}>
                        {archivo ? `${archivo.name} · ${formatoTamano(archivo.size)}` : "JPG, PNG o WEBP. Se reduce automáticamente."}
                    </Typography>
                    {requerida && !url && (
                        <FormHelperText error={Boolean(error)}>{error || "La foto es obligatoria para registrar el bien."}</FormHelperText>
                    )}
                    {error && url && <FormHelperText error>{error}</FormHelperText>}
                </Box>
            </Box>
        </Box>
    );
}
