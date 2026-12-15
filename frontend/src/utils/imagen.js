// Reduce las fotos en el navegador antes de subirlas: una foto de celular (~4 MB) queda en ~300 KB.

const LADO_MAXIMO = 1600;
const CALIDAD = 0.85;

function cargarImagen(archivo) {
    return new Promise((resolve, reject) => {
        const url = URL.createObjectURL(archivo);
        const img = new Image();
        img.onload = () => {
            URL.revokeObjectURL(url);
            resolve(img);
        };
        img.onerror = () => {
            URL.revokeObjectURL(url);
            reject(new Error("No se pudo leer la imagen"));
        };
        img.src = url;
    });
}

/**
 * Devuelve la foto como JPEG de máximo 1600 px por lado. Si el navegador no puede procesarla,
 * regresa el archivo original (el backend vuelve a validar el tipo).
 */
export async function reducirFoto(archivo) {
    try {
        const img = await cargarImagen(archivo);
        const escala = Math.min(1, LADO_MAXIMO / Math.max(img.naturalWidth, img.naturalHeight));
        const canvas = document.createElement("canvas");
        canvas.width = Math.round(img.naturalWidth * escala);
        canvas.height = Math.round(img.naturalHeight * escala);
        const ctx = canvas.getContext("2d");
        ctx.fillStyle = "#fff"; // fondo blanco para PNG con transparencia
        ctx.fillRect(0, 0, canvas.width, canvas.height);
        ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
        const blob = await new Promise((resolve) => canvas.toBlob(resolve, "image/jpeg", CALIDAD));
        if (!blob || blob.size >= archivo.size) return archivo;
        const nombre = archivo.name.replace(/\.[^.]+$/, "") + ".jpg";
        return new File([blob], nombre, { type: "image/jpeg" });
    } catch {
        return archivo;
    }
}

/** "1.2 MB", "350 KB". */
export function formatoTamano(bytes) {
    if (bytes == null) return "";
    if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
    return `${Math.max(1, Math.round(bytes / 1024))} KB`;
}
