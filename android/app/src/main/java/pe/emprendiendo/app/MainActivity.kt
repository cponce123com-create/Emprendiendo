package pe.emprendiendo.app

import android.os.Bundle
import android.net.Uri
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private data class Producto(val nombre: String, val precio: Int, val stock: Int)
private data class Deuda(val nombre: String, val saldo: Int, val foto: String? = null)
private fun dinero(c: Int) = String.format(Locale("es", "PE"), "S/ %.2f", c / 100.0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val prefs = getSharedPreferences("demo", MODE_PRIVATE)
        setContent {
            var productos by remember { mutableStateOf(leerProductos(prefs.getString("productos", null))) }
            var deudas by remember { mutableStateOf(leerDeudas(prefs.getString("deudas", null))) }
            var pantalla by remember { mutableStateOf("inicio") }
            var aviso by remember { mutableStateOf("") }
            fun guardar() {
                prefs.edit().putString("productos", JSONArray().also { a -> productos.forEach { a.put(JSONObject().put("nombre", it.nombre).put("precio", it.precio).put("stock", it.stock)) } }.toString())
                    .putString("deudas", JSONArray().also { a -> deudas.forEach { a.put(JSONObject().put("nombre", it.nombre).put("saldo", it.saldo).put("foto", it.foto ?: JSONObject.NULL)) } }.toString()).apply()
            }
            fun abrir(destino: String) { aviso = ""; pantalla = destino }
            BackHandler(pantalla != "inicio") { abrir("inicio") }
            MaterialTheme(colorScheme = lightColorScheme(primary = Verde, background = Crema, surface = Crema)) {
                Scaffold(
                    containerColor = Crema,
                    topBar = { Cabecera(pantalla) { abrir("inicio") } },
                    bottomBar = {
                        NavigationBar(containerColor = Crema) {
                            listOf(
                                Triple("inicio", "⌂", "Inicio"),
                                Triple("clientes", "♙", "Clientes"),
                                Triple("stock", "◇", "Inventario"),
                                Triple("mas", "•••", "Más")
                            ).forEach { (destino, icono, titulo) ->
                                NavigationBarItem(
                                    selected = pantalla == destino || (pantalla == "fiado" && destino == "inicio"),
                                    onClick = { abrir(destino) },
                                    icon = { Text(icono, style = MaterialTheme.typography.titleLarge) },
                                    label = { Text(titulo) },
                                    colors = NavigationBarItemDefaults.colors(indicatorColor = Menta)
                                )
                            }
                        }
                    }
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(16.dp)) {
                        if (aviso.isNotEmpty()) { Text(aviso, color = MaterialTheme.colorScheme.primary); Spacer(Modifier.height(8.dp)) }
                        when (pantalla) {
                            "inicio" -> Portada(dinero(deudas.sumOf { it.saldo }), productos.sumOf { it.stock }, ::abrir)
                            "mas" -> {
                                Text("Modo demo", style = MaterialTheme.typography.titleLarge)
                                Text("Los datos se guardan en este teléfono.")
                                var confirmar by remember { mutableStateOf(false) }
                                TextButton(onClick = { confirmar = true }) { Text("Reiniciar datos demo") }
                                if (confirmar) AlertDialog(
                                    onDismissRequest = { confirmar = false },
                                    title = { Text("¿Reiniciar los datos demo?") },
                                    text = { Text("Se perderán los fiados y cambios de stock de este teléfono.") },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            productos = iniciales()
                                            deudas = emptyList()
                                            guardar()
                                            confirmar = false
                                            aviso = "Datos demo reiniciados"
                                        }) { Text("Reiniciar") }
                                    },
                                    dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } }
                                )
                            }
                            "produccion" -> Reponer(productos) { entradas ->
                                productos = productos.mapIndexed { i, p -> p.copy(stock = p.stock + entradas[i]) }
                                guardar()
                                aviso = "Stock actualizado"
                                pantalla = "inicio"
                            }
                            "insumos" -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Insumos de ejemplo", style = MaterialTheme.typography.titleLarge)
                                listOf("Fresas · 2 kg", "Pulpa de maracuyá · 1 kg", "Bolsas · 100 unidades").forEach {
                                    Tarjeta(it, "", Menta, Modifier.fillMaxWidth())
                                }
                            }
                            "fiado" -> NuevoFiado(productos, onVolver = { pantalla = "inicio" }) { nombre, cantidades, foto ->
                                val total = cantidades.indices.sumOf { cantidades[it] * productos[it].precio }
                                productos = productos.mapIndexed { i, p -> p.copy(stock = p.stock - cantidades[i]) }
                                deudas = deudas + Deuda(nombre, total, foto)
                                guardar(); aviso = "Fiado registrado: ${dinero(total)}"; pantalla = "inicio"
                            }
                            "clientes" -> Clientes(deudas, onVolver = { pantalla = "inicio" }) { index, pago ->
                                deudas = deudas.mapIndexed { i, d -> if (i == index) d.copy(saldo = d.saldo - pago) else d }
                                guardar(); aviso = "Pago registrado: ${dinero(pago)}"; pantalla = "inicio"
                            }
                            "stock" -> Stock(productos, onVolver = { pantalla = "inicio" }) { nuevos ->
                                val salidas = productos.indices.sumOf { productos[it].stock - nuevos[it] }
                                val estimado = productos.indices.sumOf { (productos[it].stock - nuevos[it]) * productos[it].precio }
                                productos = productos.mapIndexed { i, p -> p.copy(stock = nuevos[i]) }
                                guardar(); aviso = "Salida estimada: $salidas productos · ${dinero(estimado)}. No incluye mermas ni cambios de precio."; pantalla = "inicio"
                            }
                        }
                    }
                }
            }
        }
    }
}
private val Verde = Color(0xFF005451)
private val Naranja = Color(0xFFC45100)
private val Crema = Color(0xFFFFF5E9)
private val Durazno = Color(0xFFFFE5C4)
private val Menta = Color(0xFFDFEDE2)
private val Borde = Color(0xFFE5D5C5)
private val Esquinas = RoundedCornerShape(14.dp)

@Composable
private fun Cabecera(pantalla: String, volver: () -> Unit) {
    val titulo = when (pantalla) {
        "fiado" -> "Nuevo fiado"
        "clientes" -> "Clientes y pagos"
        "stock" -> "Contar stock"
        "produccion" -> "Producción"
        "insumos" -> "Insumos"
        "mas" -> "Más"
        else -> "Marcianos Gómez"
    }
    Row(
        Modifier.fillMaxWidth().background(Verde).statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (pantalla == "inicio") Text("🍦", style = MaterialTheme.typography.headlineMedium)
        else IconButton(onClick = volver) { Text("←", color = Color.White, style = MaterialTheme.typography.headlineSmall) }
        Column {
            Text(titulo, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
            if (pantalla == "inicio") Text("Marcianos y helados artesanales", color = Color.White)
        }
    }
}

@Composable
private fun Portada(deuda: String, stock: Int, abrir: (String) -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("🏪  Mi tienda", style = MaterialTheme.typography.headlineMedium, color = Verde, fontWeight = FontWeight.Bold)
        Text("Hola, Gómez")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tarjeta("Por cobrar", deuda, Durazno, Modifier.weight(1.45f))
            Tarjeta("Stock", stock.toString(), Menta, Modifier.weight(1f))
        }
        Accion("＋  Nuevo fiado", Naranja) { abrir("fiado") }
        Accion("▣  Registrar pago", Verde) { abrir("clientes") }
        Accion("◇  Contar stock", Verde) { abrir("stock") }
        Text("Accesos rápidos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Producción" to "produccion", "Insumos" to "insumos").forEach { (titulo, destino) ->
                FilledTonalButton(
                    onClick = { abrir(destino) }, modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    shape = Esquinas, contentPadding = PaddingValues(8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Durazno, contentColor = Verde)
                ) { Text(titulo + "  ›", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun Tarjeta(titulo: String, valor: String, fondo: Color, modifier: Modifier) {
    Surface(modifier, shape = Esquinas, color = fondo, contentColor = Verde) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(titulo, fontWeight = FontWeight.Bold)
            if (valor.isNotEmpty()) Text(valor, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Accion(texto: String, fondo: Color, habilitado: Boolean = true, ejecutar: () -> Unit) {
    Button(
        onClick = ejecutar, enabled = habilitado, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = Esquinas, colors = ButtonDefaults.buttonColors(containerColor = fondo, contentColor = Color.White)
    ) { Text(texto, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun Reponer(productos: List<Producto>, guardar: (List<Int>) -> Unit) {
    val campos = remember { mutableStateListOf(*Array(productos.size) { "0" }) }
    val entradas = campos.map { it.toIntOrNull() ?: -1 }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Agregar producción", style = MaterialTheme.typography.titleLarge)
        productos.forEachIndexed { i, p ->
            OutlinedTextField(campos[i], { campos[i] = it }, label = { Text(p.nombre) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        }
        val valido = entradas.any { it > 0 } && entradas.indices.all { entradas[it] in 0..(100000 - productos[it].stock) }
        Accion("Agregar al stock", Naranja, valido) { guardar(entradas) }
    }
}

private fun sabor(nombre: String) = when (nombre) { "Fresa" -> "🍓"; "Maracuyá" -> "🍦"; else -> "🥥" }
@Composable private fun NuevoFiado(productos: List<Producto>, onVolver: () -> Unit, onGuardar: (String, List<Int>, String?) -> Unit) {
    var nombre by remember { mutableStateOf("") }
    var foto by remember { mutableStateOf<String?>(null) }
    val contexto = LocalContext.current
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val permiso = runCatching {
                contexto.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (permiso.isSuccess) foto = uri.toString()
        }
    }
    val cantidades = remember { mutableStateListOf(*Array(productos.size) { 0 }) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledTonalButton(
            onClick = { galeria.launch(arrayOf("image/*")) },
            modifier = Modifier.align(Alignment.CenterHorizontally).size(116.dp),
            contentPadding = PaddingValues(8.dp),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = Menta, contentColor = Verde)
        ) {
            val imagen = foto
            if (imagen == null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📷")
                Text("Foto opcional")
            } else FotoMiniatura(imagen, 92)
        }
        OutlinedTextField(value = nombre, onValueChange = { nombre = it }, label = { Text("Nombre del cliente") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Productos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        productos.forEachIndexed { i, p ->
            Row(
                Modifier.fillMaxWidth().border(1.dp, Borde, Esquinas).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(sabor(p.nombre), style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f)) { Text(p.nombre); Text("${dinero(p.precio)} · stock ${p.stock}") }
                TextButton(onClick = { if (cantidades[i] > 0) cantidades[i]-- }) { Text("−") }
                Text(cantidades[i].toString(), fontWeight = FontWeight.Bold)
                TextButton(onClick = { if (cantidades[i] < p.stock) cantidades[i]++ }) { Text("+") }
            }
        }
        val total = productos.indices.sumOf { productos[it].precio * cantidades[it] }
        Tarjeta("Total", dinero(total), Durazno, Modifier.fillMaxWidth())
        Accion("✓  Guardar fiado", Naranja, nombre.isNotBlank() && total > 0) { onGuardar(nombre.trim(), cantidades.toList(), foto) }
        TextButton(onClick = onVolver) { Text("Volver") }
    }
}
@Composable private fun Clientes(deudas: List<Deuda>, onVolver: () -> Unit, onPagar: (Int, Int) -> Unit) {
    var seleccionado by remember { mutableIntStateOf(-1) }
    var monto by remember { mutableStateOf("") }
    Column {
        Text("Clientes y pagos", style = MaterialTheme.typography.headlineSmall)
        if (deudas.isEmpty()) Text("Aún no hay fiados registrados.")
        LazyColumn(Modifier.weight(1f)) {
            items(deudas.indices.toList()) { i ->
                val d = deudas[i]
                d.foto?.let { FotoMiniatura(it, 40) }
                TextButton(enabled = d.saldo > 0, onClick = { seleccionado = i; monto = "" }) { Text("${d.nombre} · Pendiente ${dinero(d.saldo)}") }
                if (seleccionado == i) {
                    OutlinedTextField(value = monto, onValueChange = { monto = it }, label = { Text("Pago en soles, ej. 2.50") }, singleLine = true)
                    val centimos = try { java.math.BigDecimal(monto.trim().replace(',', '.')).movePointRight(2).intValueExact() } catch (_: Exception) { 0 }
                    Button(onClick = { onPagar(i, centimos) }, enabled = centimos > 0 && centimos <= d.saldo) { Text("Registrar pago") }
                }
            }
        }
        TextButton(onClick = onVolver) { Text("Volver") }
    }
}
@Composable private fun Stock(productos: List<Producto>, onVolver: () -> Unit, onGuardar: (List<Int>) -> Unit) {
    val valores = remember { mutableStateListOf(*productos.map { it.stock.toString() }.toTypedArray()) }
    val numeros = valores.map { it.toIntOrNull() }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Stock actual", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Registra las cantidades que te quedan de cada producto.")
        productos.forEachIndexed { i, p ->
            Row(
                Modifier.fillMaxWidth().border(1.dp, Borde, Esquinas).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(sabor(p.nombre))
                Text(p.nombre, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                OutlinedTextField(valores[i], { valores[i] = it }, label = { Text("Restante") }, modifier = Modifier.width(108.dp), singleLine = true)
            }
        }
        Tarjeta("Los fiados ya están descontados. El conteo estima la venta al contado.", "", Menta, Modifier.fillMaxWidth())
        val valido = numeros.indices.all { i -> numeros[i]?.let { it in 0..productos[i].stock } == true }
        Accion("Calcular ventas", Naranja, valido) { onGuardar(numeros.filterNotNull()) }
        TextButton(onClick = onVolver) { Text("Volver") }
    }
}
private fun iniciales() = listOf(Producto("Fresa", 250, 50), Producto("Maracuyá", 250, 50), Producto("Coco", 250, 30))
private fun leerProductos(raw: String?): List<Producto> = try { if (raw == null) iniciales() else JSONArray(raw).let { a -> (0 until a.length()).map { a.getJSONObject(it).let { p -> Producto(p.getString("nombre"), p.getInt("precio"), p.getInt("stock")) } } } } catch (_: Exception) { iniciales() }
private fun leerDeudas(raw: String?): List<Deuda> = try { if (raw == null) emptyList() else JSONArray(raw).let { a -> (0 until a.length()).map { a.getJSONObject(it).let { d -> Deuda(d.getString("nombre"), d.getInt("saldo"), if (d.isNull("foto")) null else d.optString("foto")) } } } } catch (_: Exception) { emptyList() }

@Composable
private fun FotoMiniatura(uri: String, lado: Int) {
    AndroidView(
        factory = { context -> ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
        update = { view -> view.setImageURI(Uri.parse(uri)) },
        modifier = Modifier.size(lado.dp).clip(CircleShape)
    )
}
