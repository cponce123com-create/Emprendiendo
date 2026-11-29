package pe.emprendiendo.app

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.text.Normalizer
import java.util.Locale

private fun normalizar(valor: String) = Normalizer.normalize(valor.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
internal fun coincide(nombre: String, consulta: String) = normalizar(nombre).contains(normalizar(consulta))
private fun distancia(a: String, b: String): Int {
    var fila = IntArray(b.length + 1) { it }
    for (i in a.indices) {
        val siguiente = IntArray(b.length + 1)
        siguiente[0] = i + 1
        for (j in b.indices) siguiente[j + 1] = minOf(siguiente[j] + 1, fila[j + 1] + 1, fila[j] + if (a[i] == b[j]) 0 else 1)
        fila = siguiente
    }
    return fila.last()
}

private fun buscar(productos: List<Producto>, consulta: String): List<Int> {
    val q = normalizar(consulta)
    if (q.isEmpty()) return productos.indices.toList()
    return productos.indices.mapNotNull { i ->
        val n = normalizar(productos[i].nombre)
        val palabras = n.split(' ')
        val nivel = when {
            n == q -> 0
            n.startsWith(q) -> 1
            palabras.any { it.startsWith(q) } -> 2
            n.contains(q) -> 3
            q.length >= 3 && palabras.any { kotlin.math.abs(it.length - q.length) <= 1 && distancia(q, it) <= 1 } -> 4
            else -> return@mapNotNull null
        }
        i to nivel
    }.sortedBy { it.second }.map { it.first }
}

private fun precio(p: Producto) = "S/ " + p.precio.toBigDecimal().movePointLeft(2).setScale(2).toPlainString()

private fun imagen(contexto: Context, fuente: String): Bitmap? = runCatching {
    if (fuente.startsWith("demo/")) return@runCatching contexto.assets.open(fuente).use { BitmapFactory.decodeStream(it) }
    val uri = Uri.parse(fuente)
    val opciones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contexto.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opciones) }
    opciones.inJustDecodeBounds = false
    opciones.inSampleSize = 1
    while (maxOf(opciones.outWidth, opciones.outHeight) / opciones.inSampleSize > 320) opciones.inSampleSize *= 2
    contexto.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opciones) }
}.getOrNull()

@Composable internal fun MiniProducto(p: Producto) {
    val contexto = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, p.foto) {
        value = null
        value = withContext(Dispatchers.IO) { p.foto?.let { imagen(contexto, it) } }
    }
    val foto = bitmap
    if (foto == null) Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(p.nombre.take(1), Modifier.padding(12.dp))
    } else Image(foto.asImageBitmap(), p.nombre, Modifier.size(44.dp), contentScale = ContentScale.Crop)
}

@Composable internal fun Catalogo(productos: List<Producto>, guardar: (Int?, Producto) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var consulta by rememberSaveable { mutableStateOf("") }
    var mensaje by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var editar by rememberSaveable { mutableIntStateOf(-2) }
    var nombre by rememberSaveable { mutableStateOf("") }
    var descripcion by rememberSaveable { mutableStateOf("") }
    var importe by rememberSaveable { mutableStateOf("") }
    var foto by rememberSaveable { mutableStateOf<String?>(null) }
    fun abrir(i: Int) {
        val p = productos.getOrNull(i)
        nombre = p?.nombre.orEmpty()
        importe = p?.let { precio(it).removePrefix("S/ ") }.orEmpty()
        descripcion = p?.descripcion.orEmpty()
        foto = p?.foto
        editar = i
    }
    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            foto = uri.toString()
        }.onFailure { mensaje = "No se pudo abrir la foto." }
    }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            ocupado = true
            try {
                withContext(Dispatchers.IO) { escribirPdf(ctx, uri, productos) }
                val envio = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                envio.clipData = android.content.ClipData.newRawUri("Catálogo", uri)
                envio.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(Intent.createChooser(envio, "Compartir catálogo"))
                mensaje = "Catálogo guardado"
            } catch (e: Exception) { mensaje = "No se pudo completar la exportación." }
            finally { ocupado = false }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(consulta, { consulta = it }, label = { Text("Buscar producto o consultar precio") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row {
            TextButton(onClick = { abrir(-1) }) { Text("Nuevo producto") }
            TextButton(enabled = !ocupado && productos.isNotEmpty(), onClick = { exportar.launch("Catalogo-productos.pdf") }) { Text(if (ocupado) "Exportando…" else "Compartir PDF") }
        }
        if (mensaje.isNotEmpty()) Text(mensaje)
        val indices = remember(productos, consulta) { buscar(productos, consulta) }
        val lista = rememberLazyListState()
        LaunchedEffect(consulta) { lista.scrollToItem(0) }
        if (indices.isEmpty()) Text("Sin coincidencias")
        LazyColumn(state = lista) {
            items(indices, key = { it }) { i ->
                val p = productos[i]
                ListItem(headlineContent = { Text(p.nombre) }, supportingContent = { Column { Text(precio(p)); if (p.descripcion.isNotBlank()) Text(p.descripcion) } },
                    leadingContent = { MiniProducto(p) }, trailingContent = { TextButton(onClick = { abrir(i) }) { Text("Editar") } })
            }
        }
    }
    if (editar >= -1) AlertDialog(onDismissRequest = { editar = -2 }, title = { Text(if (editar < 0) "Nuevo producto" else "Editar producto") },
        text = { Column {
            OutlinedTextField(nombre, { nombre = it.take(100) }, label = { Text("Nombre") }, singleLine = true)
            OutlinedTextField(descripcion, { descripcion = it.take(180) }, label = { Text("Descripción") })
            OutlinedTextField(importe, { importe = it }, label = { Text("Precio en soles") }, singleLine = true)
            TextButton(onClick = { elegir.launch(arrayOf("image/*")) }) { Text(if (foto == null) "Elegir foto" else "Cambiar foto") }
        } },
        confirmButton = {
            val centimos = runCatching { importe.trim().replace(',', '.').toBigDecimal().movePointRight(2).intValueExact() }.getOrNull()
            TextButton(enabled = nombre.isNotBlank() && centimos != null && centimos > 0, onClick = {
                guardar(editar.takeIf { it >= 0 }, Producto(nombre.trim(), centimos!!, productos.getOrNull(editar)?.stock ?: 0, foto, descripcion.trim()))
                editar = -2
            }) { Text("Guardar") }
        }, dismissButton = { TextButton(onClick = { editar = -2 }) { Text("Cancelar") } })
}

private fun escribirPdf(ctx: Context, uri: Uri, productos: List<Producto>) {
    val paginas = productos.chunked(8)
    val pdf = PdfDocument()
    try {
        paginas.forEachIndexed { indice, grupo ->
            val pagina = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, indice + 1).create())
            val c = pagina.canvas
            val tinta = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            fun texto(valor: String, x: Float, y: Float, tam: Float, color: Int, negrita: Boolean = false) {
                tinta.color = color
                tinta.textSize = tam
                tinta.typeface = if (negrita) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                c.drawText(valor, x, y, tinta)
            }
            val verde = Color.rgb(0, 78, 75)
            c.drawColor(Color.rgb(12, 58, 59))
            tinta.style = Paint.Style.STROKE
            tinta.strokeWidth = 1.25f
            tinta.color = Color.rgb(30, 83, 82)
            for (y in -60..900 step 72) {
                for (x in -72..660 step 72) {
                    c.drawArc(RectF(x.toFloat(), y.toFloat(), x + 72f, y + 72f), 90f, 180f, false, tinta)
                    c.drawArc(RectF(x + 7f, y + 7f, x + 65f, y + 65f), 90f, 180f, false, tinta)
                }
            }
            tinta.style = Paint.Style.FILL
            tinta.color = verde
            c.drawRect(0f, 0f, 595f, 110f, tinta)
            tinta.color = Color.rgb(238, 165, 76)
            c.drawRect(32f, 98f, 135f, 101f, tinta)
            for (i in 0..5) {
                tinta.style = Paint.Style.STROKE
                tinta.color = Color.rgb(34, 109, 103)
                tinta.strokeWidth = 2f
                c.drawCircle(545f, -22f, 34f + i * 13f, tinta)
            }
            tinta.style = Paint.Style.FILL
            texto("MARCIANOS GÓMEZ", 32f, 39f, 14f, Color.WHITE)
            texto("Catálogo de productos", 32f, 82f, 32f, Color.WHITE, true)
            grupo.forEachIndexed { fila, p ->
                val y = 132f + fila * 80f
                tinta.color = if (fila % 2 == 0) Color.rgb(249, 241, 221) else Color.rgb(222, 237, 226)
                c.drawRoundRect(28f, y, 567f, y + 70f, 10f, 10f, tinta)
                val bm = p.foto?.let { imagen(ctx, it) }
                if (bm != null) {
                    val lado = minOf(bm.width, bm.height)
                    val x = (bm.width - lado) / 2
                    val top = (bm.height - lado) / 2
                    c.drawBitmap(bm, Rect(x, top, x + lado, top + lado), RectF(36f, y+6f, 94f, y+64f), tinta)
                } else texto(p.nombre.take(1), 54f, y+44f, 22f, verde, true)
                val titulo = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 17f; typeface = Typeface.DEFAULT_BOLD }
                val corto = android.text.TextUtils.ellipsize(p.nombre, titulo, 435f, android.text.TextUtils.TruncateAt.END).toString()
                texto(corto, 108f, y+23f, 17f, verde, true)
                val detalle = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
                texto(android.text.TextUtils.ellipsize(p.descripcion, detalle, 435f, android.text.TextUtils.TruncateAt.END).toString(), 108f, y+41f, 11f, verde)
                texto(precio(p), 108f, y+61f, 15f, Color.rgb(157, 65, 6))
            }
            texto("Catálogo  ·  " + (indice+1) + " / " + paginas.size, 32f, 807f, 12f, Color.WHITE)
            pdf.finishPage(pagina)
        }
        requireNotNull(ctx.contentResolver.openOutputStream(uri, "wt")).use { pdf.writeTo(it) }
    } finally { pdf.close() }
}
