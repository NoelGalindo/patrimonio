import { useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import {
    Alert,
    Box,
    Button,
    Card,
    CardContent,
    CircularProgress,
    Divider,
    Grid,
    InputAdornment,
    MenuItem,
    Tab,
    Tabs,
    TextField,
    Typography,
} from "@mui/material";
import SaveIcon from "@mui/icons-material/Save";
import ClearIcon from "@mui/icons-material/Clear";
import ArrowBackIcon from "@mui/icons-material/ArrowBack";
import PictureAsPdfIcon from "@mui/icons-material/PictureAsPdfOutlined";
import UploadFileIcon from "@mui/icons-material/UploadFileOutlined";
import useFetch from "../hooks/useFetch";
import { bienesApi } from "../api/endpoints";
import { CLAVES_TIPO, TIPOS_BIEN, aFormulario, aPeticion, formularioVacio } from "../bienes/tiposBien";
import AreaSelect from "../components/AreaSelect";
import ArchivoBien from "../components/ArchivoBien";
import CuentaContableSelect from "../components/CuentaContableSelect";
import SelectorFoto from "../components/SelectorFoto";
import Aviso from "../components/Aviso";
import EncabezadoPagina from "../components/EncabezadoPagina";
import { formatoTamano } from "../utils/imagen";

export default function Altas() {
    const [searchParams, setSearchParams] = useSearchParams();
    const tipoParam = searchParams.get("tipo");
    const tipo = CLAVES_TIPO.includes(tipoParam) ? tipoParam : "muebles";
    const id = searchParams.get("id");

    const { data: bien, error, cargando } = useFetch(id ? `/bienes/${tipo}/${id}` : null);
    const editando = Boolean(id);

    return (
        <Box sx={{ display: "flex", flexDirection: "column", gap: 3 }}>
            <EncabezadoPagina
                titulo={editando ? "Editar bien" : "Alta de Bien Municipal"}
                descripcion="Captura la información según la relación oficial de cada tipo de bien."
            />

            <Card>
                <Tabs
                    value={tipo}
                    onChange={(_, t) => setSearchParams({ tipo: t })}
                    sx={{ px: { xs: 0, sm: 2 }, borderBottom: 1, borderColor: "divider" }}
                >
                    {CLAVES_TIPO.map((t) => (
                        <Tab key={t} value={t} label={TIPOS_BIEN[t].label} disabled={editando && t !== tipo} sx={{ fontWeight: 700 }} />
                    ))}
                </Tabs>
                <CardContent sx={{ p: { xs: 2.5, md: 4 } }}>
                    {error && <Alert severity="error">{error.message}</Alert>}
                    {editando && cargando && !bien && (
                        <Box sx={{ display: "grid", placeItems: "center", py: 6 }}>
                            <CircularProgress />
                        </Box>
                    )}
                    {(!editando || (bien && !error)) && (
                        <FormularioBien
                            // El key reinicia el formulario al cambiar de tipo o de bien
                            key={`${tipo}-${id ?? "nuevo"}-${bien?.actualizadoEn ?? ""}`}
                            tipo={tipo}
                            bienId={id}
                            bien={editando ? bien : null}
                            inicial={editando ? aFormulario(tipo, bien) : formularioVacio(tipo)}
                        />
                    )}
                </CardContent>
            </Card>
        </Box>
    );
}

function FormularioBien({ tipo, bienId, bien, inicial }) {
    const navigate = useNavigate();
    const def = TIPOS_BIEN[tipo];
    const [form, setForm] = useState(inicial);
    const [errores, setErrores] = useState({});
    const [errorGeneral, setErrorGeneral] = useState("");
    const [guardando, setGuardando] = useState(false);
    const [aviso, setAviso] = useState(null);
    // Archivo del alta: foto (muebles, obligatoria) o PDF (inmuebles y vehículos, opcional)
    const [archivo, setArchivo] = useState(null);
    const [reinicio, setReinicio] = useState(0);
    const conFoto = def.archivo === "foto";
    const faltaFoto = !bienId && conFoto && !archivo;

    const set = (name, value) => setForm((f) => ({ ...f, [name]: value }));

    const limpiar = () => {
        setForm(formularioVacio(tipo));
        setArchivo(null);
        setReinicio((r) => r + 1); // reinicia el selector de foto / PDF
    };

    const guardar = async (e) => {
        e.preventDefault();
        setGuardando(true);
        setErrores({});
        setErrorGeneral("");
        try {
            const body = aPeticion(tipo, form);
            if (bienId) {
                await bienesApi.actualizar(tipo, bienId, body);
                navigate(`/dashboard/inventario?tipo=${tipo}`);
                return;
            }
            if (conFoto) {
                const creado = await bienesApi.crearMueble(body, archivo);
                setAviso({ tipo: "success", mensaje: `Se registró el ${def.singular} ${creado[def.clave]} con su foto.` });
            } else {
                const creado = await bienesApi.crear(tipo, body);
                let mensaje = `Se registró el ${def.singular} ${creado[def.clave]}.`;
                let nivel = "success";
                if (archivo) {
                    try {
                        await bienesApi.subirArchivo(tipo, creado.id, "documento", archivo);
                        mensaje = `Se registró el ${def.singular} ${creado[def.clave]} con su documentación PDF.`;
                    } catch (errPdf) {
                        nivel = "warning";
                        mensaje = `Se registró el ${def.singular} ${creado[def.clave]}, pero el PDF no se pudo subir (${errPdf.message}). Súbelo desde el detalle del bien.`;
                    }
                }
                setAviso({ tipo: nivel, mensaje });
            }
            limpiar();
        } catch (err) {
            setErrores(err.campos ?? {});
            setErrorGeneral(err.message);
        } finally {
            setGuardando(false);
        }
    };

    const renderCampo = (c) => {
        const comun = {
            fullWidth: true,
            label: c.label,
            required: c.required,
            value: form[c.name] ?? "",
            onChange: (e) => set(c.name, e.target.value),
            error: Boolean(errores[c.name]),
            helperText: errores[c.name] ?? c.ayuda,
            placeholder: c.placeholder,
        };
        if (c.opciones) {
            return (
                <TextField {...comun} select>
                    <MenuItem value="">
                        <em>Sin especificar</em>
                    </MenuItem>
                    {c.opciones.map((o) => (
                        <MenuItem key={o} value={o}>
                            {o}
                        </MenuItem>
                    ))}
                </TextField>
            );
        }
        switch (c.type) {
            case "textarea":
                return <TextField {...comun} multiline minRows={2} />;
            case "date":
                return <TextField {...comun} type="date" slotProps={{ inputLabel: { shrink: true } }} />;
            case "number":
                return <TextField {...comun} type="number" slotProps={{ htmlInput: { step: "any" } }} />;
            case "money":
                return (
                    <TextField
                        {...comun}
                        type="number"
                        slotProps={{
                            htmlInput: { step: "0.01", min: 0 },
                            input: { startAdornment: <InputAdornment position="start">$</InputAdornment> },
                        }}
                    />
                );
            default:
                return <TextField {...comun} />;
        }
    };

    return (
        <Box component="form" onSubmit={guardar} sx={{ display: "flex", flexDirection: "column", gap: 3.5 }}>
            <Box>
                <Typography variant="subtitle1" sx={{ fontWeight: "700", color: "primary.main", mb: 2 }}>
                    Área de adscripción
                </Typography>
                <AreaSelect
                    label={tipo === "vehiculos" ? "Área designada" : "Área"}
                    required
                    value={form.areaId}
                    onChange={(v) => set("areaId", v)}
                    error={Boolean(errores.areaId)}
                    helperText={errores.areaId}
                    sx={{ maxWidth: { sm: 560 } }}
                />
            </Box>

            <Box>
                <Divider sx={{ mb: 3 }} />
                <Typography variant="subtitle1" sx={{ fontWeight: "700", color: "primary.main", mb: 2 }}>
                    Clasificación contable
                </Typography>
                <CuentaContableSelect
                    tipoContable={def.tipoContable}
                    required
                    value={form.cuentaContableId}
                    onChange={(v) => set("cuentaContableId", v)}
                    error={Boolean(errores.cuentaContableId)}
                    helperText={errores.cuentaContableId}
                    sx={{ maxWidth: { sm: 560 } }}
                />
            </Box>

            <Box>
                <Divider sx={{ mb: 3 }} />
                <Typography variant="subtitle1" sx={{ fontWeight: "700", color: "primary.main", mb: 0.5 }}>
                    {conFoto ? "Fotografía del bien" : "Documentación (PDF)"}
                </Typography>
                <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
                    {conFoto
                        ? "Obligatoria. En el celular puedes tomarla con la cámara."
                        : tipo === "vehiculos"
                          ? "Un solo PDF con la factura y toda la documentación del vehículo (opcional; también se puede subir después)."
                          : "Un solo PDF con toda la documentación del inmueble (opcional; también se puede subir después)."}
                </Typography>
                {bienId && bien ? (
                    <ArchivoBien tipo={tipo} bien={bien} puedeEditar />
                ) : conFoto ? (
                    <SelectorFoto key={reinicio} archivo={archivo} onChange={setArchivo} requerida />
                ) : (
                    <SelectorPdf key={reinicio} archivo={archivo} onChange={setArchivo} />
                )}
            </Box>

            {def.secciones.map((s) => (
                <Box key={s.titulo}>
                    <Divider sx={{ mb: 3 }} />
                    <Typography variant="subtitle1" sx={{ fontWeight: "700", color: "primary.main", mb: 2 }}>
                        {s.titulo}
                    </Typography>
                    <Grid container spacing={2.5}>
                        {s.campos.map((c) => (
                            <Grid key={c.name} size={{ xs: 12, sm: c.size >= 6 ? 12 : 6, md: c.size }}>
                                {renderCampo(c)}
                            </Grid>
                        ))}
                    </Grid>
                </Box>
            ))}

            {errorGeneral && <Alert severity="error">{errorGeneral}</Alert>}

            <Box
                sx={{
                    display: "flex",
                    flexDirection: { xs: "column-reverse", sm: "row" },
                    justifyContent: "flex-end",
                    gap: 2,
                    mt: 1,
                }}
            >
                {bienId ? (
                    <Button variant="outlined" startIcon={<ArrowBackIcon />} onClick={() => navigate(-1)}>
                        Volver
                    </Button>
                ) : (
                    <Button variant="outlined" color="error" startIcon={<ClearIcon />} onClick={limpiar}>
                        Limpiar formulario
                    </Button>
                )}
                <Button type="submit" variant="contained" color="primary" startIcon={<SaveIcon />} disabled={guardando || faltaFoto} sx={{ px: 4 }}>
                    {guardando ? "Guardando…" : bienId ? "Guardar cambios" : `Registrar ${def.singular}`}
                </Button>
            </Box>

            <Aviso aviso={aviso} onClose={() => setAviso(null)} />
        </Box>
    );
}

/** PDF de documentación para el alta de inmuebles y vehículos (se sube después de crear el bien). */
function SelectorPdf({ archivo, onChange }) {
    const entrada = useRef(null);
    const [error, setError] = useState("");
    return (
        <Box sx={{ display: "flex", alignItems: "center", gap: 1.5, flexWrap: "wrap" }}>
            <input
                ref={entrada}
                type="file"
                accept="application/pdf,.pdf"
                hidden
                onChange={(e) => {
                    const f = e.target.files?.[0];
                    e.target.value = "";
                    if (!f) return;
                    if (f.type !== "application/pdf" && !f.name.toLowerCase().endsWith(".pdf")) {
                        setError("Elige un archivo PDF");
                        return;
                    }
                    if (f.size > 25 * 1024 * 1024) {
                        setError("El PDF pesa más de 25 MB");
                        return;
                    }
                    setError("");
                    onChange(f);
                }}
            />
            <PictureAsPdfIcon color={archivo ? "error" : "disabled"} sx={{ fontSize: 36 }} />
            <Typography variant="body2" sx={{ fontWeight: 600, flexGrow: 1, wordBreak: "break-word" }}>
                {archivo ? `${archivo.name} · ${formatoTamano(archivo.size)}` : "Ningún PDF seleccionado"}
            </Typography>
            <Button variant="outlined" startIcon={<UploadFileIcon />} onClick={() => entrada.current?.click()}>
                {archivo ? "Cambiar PDF" : "Elegir PDF"}
            </Button>
            {archivo && (
                <Button color="error" onClick={() => onChange(null)}>
                    Quitar
                </Button>
            )}
            {error && <Alert severity="error" sx={{ width: "100%" }}>{error}</Alert>}
        </Box>
    );
}
