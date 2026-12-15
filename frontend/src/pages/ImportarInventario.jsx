import { useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
    Alert,
    AlertTitle,
    Box,
    Button,
    Card,
    CardContent,
    Chip,
    Grid,
    LinearProgress,
    MenuItem,
    TextField,
    Tooltip,
    Typography,
} from "@mui/material";
import UploadFileIcon from "@mui/icons-material/UploadFileOutlined";
import ArrowBackIcon from "@mui/icons-material/ArrowBack";
import CheckCircleIcon from "@mui/icons-material/CheckCircleOutlined";
import useFetch from "../hooks/useFetch";
import { importacionApi } from "../api/endpoints";
import AreaSelect from "../components/AreaSelect";
import EncabezadoPagina from "../components/EncabezadoPagina";
import TablaResponsiva from "../components/TablaResponsiva";
import { formatoFecha, formatoMoneda } from "../utils/formato";

/** Carga de inventario de bienes muebles desde el formato de Excel de Patrimonio (solo PATRIMONIO). */
export default function ImportarInventario() {
    const navigate = useNavigate();
    const entrada = useRef(null);
    const [analizando, setAnalizando] = useState(false);
    const [error, setError] = useState("");
    const [analisis, setAnalisis] = useState(null);
    const [filas, setFilas] = useState([]);
    const [areaId, setAreaId] = useState("");
    const [cuentaMasiva, setCuentaMasiva] = useState("");
    const [guardando, setGuardando] = useState(false);
    const [resultado, setResultado] = useState(null);
    const { data: cuentas } = useFetch("/catalogos/cuentas-contables", { tipoBien: "MUEBLE" });

    const elegirArchivo = async (e) => {
        const archivo = e.target.files?.[0];
        e.target.value = ""; // permite volver a elegir el mismo archivo
        if (!archivo) return;
        setAnalizando(true);
        setError("");
        setResultado(null);
        try {
            const a = await importacionApi.analizar(archivo);
            setAnalisis(a);
            setFilas(a.filas.map((f) => ({ ...f, incluir: true })));
            setAreaId(a.areaSugerida?.id ?? "");
        } catch (err) {
            setError(err.message);
            setAnalisis(null);
        } finally {
            setAnalizando(false);
        }
    };

    const cambiarCuenta = (fila, cuentaContableId) =>
        setFilas((fs) => fs.map((f) => (f.fila === fila ? { ...f, datos: { ...f.datos, cuentaContableId } } : f)));

    const incluidas = filas.filter((f) => f.incluir);
    const sinCuenta = incluidas.filter((f) => !f.datos.cuentaContableId);

    const asignarMasiva = () => {
        setFilas((fs) =>
            fs.map((f) => (f.incluir && !f.datos.cuentaContableId ? { ...f, datos: { ...f.datos, cuentaContableId: cuentaMasiva } } : f))
        );
    };

    const confirmar = async () => {
        setGuardando(true);
        setError("");
        try {
            const r = await importacionApi.confirmar({
                areaId: Number(areaId),
                archivo: analisis.archivo,
                filas: incluidas.map((f) => ({
                    fila: f.fila,
                    datos: { ...f.datos, areaId: Number(areaId), cuentaContableId: Number(f.datos.cuentaContableId) },
                })),
            });
            setResultado(r);
        } catch (err) {
            setError(err.campos ? `${err.message}: ${Object.values(err.campos).join(". ")}` : err.message);
        } finally {
            setGuardando(false);
        }
    };

    const reiniciar = () => {
        setAnalisis(null);
        setFilas([]);
        setResultado(null);
        setError("");
        setCuentaMasiva("");
    };

    const selectorArchivo = (
        <input ref={entrada} type="file" accept=".xlsx,.xls" hidden onChange={elegirArchivo} />
    );

    // ---------- Resultado ----------
    if (resultado) {
        return (
            <Box sx={{ display: "flex", flexDirection: "column", gap: 3 }}>
                <EncabezadoPagina titulo="Cargar inventario desde Excel" />
                <Alert severity="success" icon={<CheckCircleIcon />}>
                    <AlertTitle sx={{ fontWeight: 800 }}>
                        Se cargaron {resultado.creados} {resultado.creados === 1 ? "bien" : "bienes"}
                    </AlertTitle>
                    Cada uno quedó con su alta en el historial ("Alta por importación de Excel").
                </Alert>
                {resultado.omitidas.length > 0 && <TablaOmitidas omitidas={resultado.omitidas} titulo="No se cargaron" />}
                <Box sx={{ display: "flex", gap: 1.5, flexWrap: "wrap" }}>
                    <Button variant="contained" onClick={() => navigate("/dashboard/inventario")}>Ver en el inventario</Button>
                    <Button variant="outlined" onClick={reiniciar}>Cargar otro archivo</Button>
                </Box>
            </Box>
        );
    }

    // ---------- Elegir archivo ----------
    if (!analisis) {
        return (
            <Box sx={{ display: "flex", flexDirection: "column", gap: 3 }}>
                <EncabezadoPagina
                    titulo="Cargar inventario desde Excel"
                    descripcion="Sube el formato de inventario de bienes muebles de un área. Antes de guardar podrás revisar cada bien."
                >
                    <Button startIcon={<ArrowBackIcon />} onClick={() => navigate("/dashboard/inventario")}>Volver</Button>
                </EncabezadoPagina>
                <Card>
                    <CardContent sx={{ textAlign: "center", py: { xs: 4, sm: 6 } }}>
                        {selectorArchivo}
                        <UploadFileIcon sx={{ fontSize: 56, color: "primary.main", mb: 1 }} />
                        <Typography variant="h6" sx={{ fontWeight: 800 }}>Elige el archivo de Excel</Typography>
                        <Typography variant="body2" color="text.secondary" sx={{ mb: 3, maxWidth: 560, mx: "auto" }}>
                            Formato "INVENTARIO BIENES MUEBLES / ÁREA" (.xlsx o .xls). Se lee la hoja del inventario; las hojas
                            TRASPASOS y BAJAS se ignoran. Nada se guarda hasta que confirmes.
                        </Typography>
                        <Button variant="contained" size="large" disabled={analizando} onClick={() => entrada.current?.click()}>
                            {analizando ? "Leyendo archivo…" : "Elegir archivo"}
                        </Button>
                        {analizando && <LinearProgress sx={{ mt: 3, maxWidth: 360, mx: "auto" }} />}
                        {error && <Alert severity="error" sx={{ mt: 3, textAlign: "left" }}>{error}</Alert>}
                    </CardContent>
                </Card>
            </Box>
        );
    }

    // ---------- Vista previa ----------
    const opcionesCuenta = cuentas ?? [];
    const puedeConfirmar = incluidas.length > 0 && areaId !== "" && sinCuenta.length === 0 && !guardando;

    return (
        <Box sx={{ display: "flex", flexDirection: "column", gap: 3 }}>
            {selectorArchivo}
            <EncabezadoPagina
                titulo="Revisar antes de cargar"
                descripcion={`${analisis.archivo} · hoja ${analisis.hoja}${analisis.titulo ? ` · ${analisis.titulo}` : ""}`}
            >
                <Button startIcon={<ArrowBackIcon />} onClick={reiniciar} disabled={guardando}>Cambiar archivo</Button>
            </EncabezadoPagina>

            <Card>
                <CardContent>
                    <Grid container spacing={2.5}>
                        <Grid size={{ xs: 12, md: 6 }}>
                            <AreaSelect
                                label="Área a la que pertenecen los bienes"
                                required
                                value={areaId}
                                onChange={setAreaId}
                                helperText={
                                    analisis.areaSugerida
                                        ? `Detectada en el Excel: ${analisis.areaEnTitulo ?? analisis.areaSugerida.nombre}`
                                        : analisis.areaEnTitulo
                                          ? `El Excel dice "${analisis.areaEnTitulo}", pero no coincide con un área registrada: elígela`
                                          : "Elige el área"
                                }
                                error={areaId === ""}
                            />
                        </Grid>
                        <Grid size={{ xs: 12, md: 6 }}>
                            <Box sx={{ display: "flex", gap: 1, alignItems: "flex-start", flexDirection: { xs: "column", sm: "row" } }}>
                                <TextField
                                    select
                                    fullWidth
                                    label="Cuenta para las filas sin cuenta"
                                    value={cuentaMasiva}
                                    onChange={(e) => setCuentaMasiva(e.target.value)}
                                    helperText={`${sinCuenta.length} ${sinCuenta.length === 1 ? "fila" : "filas"} sin cuenta`}
                                >
                                    {opcionesCuenta.map((c) => (
                                        <MenuItem key={c.id} value={c.id}>{c.clave} — {c.concepto}</MenuItem>
                                    ))}
                                </TextField>
                                <Button
                                    variant="outlined"
                                    sx={{ whiteSpace: "nowrap", mt: { sm: 0.25 } }}
                                    disabled={!cuentaMasiva || sinCuenta.length === 0}
                                    onClick={asignarMasiva}
                                >
                                    Asignar
                                </Button>
                            </Box>
                        </Grid>
                    </Grid>
                    <Box sx={{ display: "flex", gap: 1, flexWrap: "wrap", mt: 2 }}>
                        <Chip color="primary" label={`${incluidas.length} por cargar`} sx={{ fontWeight: 700 }} />
                        {filas.length !== incluidas.length && <Chip label={`${filas.length - incluidas.length} excluidos por ti`} />}
                        {analisis.omitidas.length > 0 && (
                            <Chip color="warning" label={`${analisis.omitidas.length} no se pueden cargar`} sx={{ fontWeight: 700 }} />
                        )}
                    </Box>
                </CardContent>
            </Card>

            <TablaResponsiva
                minWidth={1000}
                filas={filas}
                getKey={(f) => f.fila}
                textoVacio="No hay bienes nuevos en este archivo."
                seleccion={{
                    esSeleccionada: (f) => f.incluir,
                    alternar: (f) => setFilas((fs) => fs.map((x) => (x.fila === f.fila ? { ...x, incluir: !x.incluir } : x))),
                }}
                columnas={[
                    { id: "inv", label: "Inventario", render: (f) => f.datos.noControlInventario, principal: true },
                    { id: "desc", label: "Descripción", render: (f) => f.datos.descripcion, secundaria: true },
                    {
                        id: "marca",
                        label: "Marca / modelo",
                        render: (f) => [f.datos.marca, f.datos.modelo].filter(Boolean).join(" ") || "—",
                    },
                    { id: "estado", label: "Estado", render: (f) => f.datos.estado ?? "—" },
                    { id: "costo", label: "Costo", align: "right", render: (f) => formatoMoneda(f.datos.costo) || "—" },
                    {
                        id: "fecha",
                        label: "Fecha base",
                        render: (f) =>
                            f.datos.fechaFactura ? (
                                formatoFecha(f.datos.fechaFactura)
                            ) : f.datos.fechaResguardo ? (
                                <Tooltip title="Sin factura: la depreciación se calcula desde la fecha de resguardo">
                                    <span>{formatoFecha(f.datos.fechaResguardo)} (resguardo)</span>
                                </Tooltip>
                            ) : (
                                "—"
                            ),
                    },
                    {
                        id: "cuenta",
                        label: "Cuenta contable",
                        render: (f) => (
                            <TextField
                                select
                                size="small"
                                value={f.datos.cuentaContableId ?? ""}
                                onChange={(e) => cambiarCuenta(f.fila, e.target.value)}
                                onClick={(e) => e.stopPropagation()}
                                error={f.incluir && !f.datos.cuentaContableId}
                                sx={{ minWidth: { sm: 220 }, maxWidth: "100%" }}
                                slotProps={{ select: { displayEmpty: true } }}
                            >
                                <MenuItem value="" disabled>
                                    <em>Elegir cuenta…</em>
                                </MenuItem>
                                {opcionesCuenta.map((c) => (
                                    <MenuItem key={c.id} value={c.id}>{c.clave} — {c.concepto}</MenuItem>
                                ))}
                            </TextField>
                        ),
                    },
                    {
                        id: "avisos",
                        label: "Avisos",
                        soloEscritorio: true,
                        render: (f) =>
                            f.avisos.length ? (
                                <Tooltip title={f.avisos.join(" · ")}>
                                    <Chip size="small" color="warning" variant="outlined" label={`${f.avisos.length} aviso${f.avisos.length > 1 ? "s" : ""}`} />
                                </Tooltip>
                            ) : (
                                ""
                            ),
                    },
                    { id: "fila", label: "Fila", align: "right", render: (f) => f.fila, soloEscritorio: true },
                ]}
            />

            {analisis.omitidas.length > 0 && <TablaOmitidas omitidas={analisis.omitidas} titulo="No se pueden cargar" />}

            {error && <Alert severity="error">{error}</Alert>}
            {sinCuenta.length > 0 && (
                <Alert severity="info">
                    Falta la cuenta contable en {sinCuenta.length} {sinCuenta.length === 1 ? "bien" : "bienes"}: elígela en la tabla o
                    asígnala a todos los que falten arriba.
                </Alert>
            )}
            <Box sx={{ display: "flex", justifyContent: "flex-end", gap: 1.5, flexWrap: "wrap" }}>
                <Button onClick={reiniciar} disabled={guardando}>Cancelar</Button>
                <Button variant="contained" size="large" disabled={!puedeConfirmar} onClick={confirmar}>
                    {guardando ? "Cargando…" : `Cargar ${incluidas.length} ${incluidas.length === 1 ? "bien" : "bienes"}`}
                </Button>
            </Box>
            {guardando && <LinearProgress />}
        </Box>
    );
}

function TablaOmitidas({ omitidas, titulo }) {
    return (
        <Box>
            <Typography variant="subtitle1" sx={{ fontWeight: 800, color: "warning.dark", mb: 1 }}>
                {titulo} ({omitidas.length})
            </Typography>
            <TablaResponsiva
                minWidth={600}
                filas={omitidas}
                getKey={(o) => `${o.fila}-${o.noControlInventario}`}
                colorEncabezado="rgba(237, 108, 2, 0.06)"
                columnas={[
                    { id: "inv", label: "Inventario", render: (o) => o.noControlInventario ?? "—", principal: true },
                    { id: "desc", label: "Descripción", render: (o) => o.descripcion ?? "—" },
                    { id: "motivo", label: "Motivo", render: (o) => o.motivo, secundaria: true },
                    { id: "fila", label: "Fila del Excel", align: "right", render: (o) => o.fila },
                ]}
            />
        </Box>
    );
}
