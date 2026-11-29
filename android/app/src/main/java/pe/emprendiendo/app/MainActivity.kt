package pe.emprendiendo.app

import android.os.Bundle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import java.text.DateFormat
import java.util.Date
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

internal data class Producto(val nombre: String, val precio: Int, val stock: Int, val foto: String? = null, val descripcion: String = "")
private data class Abono(val centimos: Int, val fecha: Long)
private data class Deuda(
    val nombre: String,
    val saldo: Int,
    val foto: String? = null,
    val detalle: String? = null,
    val fecha: Long? = null,
    val abonos: List<Abono> = emptyList()
)

private data class LineaCierre(
    val nombre: String, val anterior: Int, val restante: Int, val merma: Int,
    val regalo: Int, val precio: Int
) {
    val contado get() = anterior - restante - merma - regalo
    val importe get() = contado.toLong() * precio
}

private fun dinero(c: Int) = dinero(c.toLong())
private fun dinero(c: Long) = String.format(Locale("es", "PE"), "S/ %.2f", c.toBigDecimal().movePointLeft(2))
private fun fecha(valor: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale("es", "PE")).format(Date(valor))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val prefs = getSharedPreferences("demo", MODE_PRIVATE)
        setContent {
            var productos by remember { mutableStateOf(runCatching { leerProductos(prefs.getString("productos", null)) }.getOrDefault(emptyList())) }
            var deudas by remember { mutableStateOf(runCatching { leerDeudas(prefs.getString("deudas", null)) }.getOrDefault(emptyList())) }
            var extras by remember { mutableStateOf(prefs.getString("herramientas","[]") ?: "[]") }
            var favoritos by remember { mutableStateOf(prefs.getString("favoritos","fiado,stock,produccion")!!.split(",").filter { it in accesos }) }
            var deudaElegida by rememberSaveable { mutableIntStateOf(-1) }
            val reservas = remember(extras, productos.size) {
                val lineas = runCatching { registros(extras) }.getOrDefault(emptyList()).filter { it.optString("estado") == "Confirmado" }.map { it.getJSONObject("lineas") }
                productos.indices.map { i -> lineas.sumOf { it.optInt(i.toString()) } }
            }
            var pantalla by rememberSaveable { mutableStateOf("inicio") }
            val formularios = rememberSaveableStateHolder()
            val cierres = remember { mutableStateListOf(*runCatching { leerCierres(prefs.getString("cierres", null)) }.getOrDefault(emptyList()).toTypedArray()) }
            val datosInvalidos = remember {
                runCatching {
                    registros(extras)
                    leerProductos(prefs.getString("productos", null))
                    leerDeudas(prefs.getString("deudas", null))
                    leerCierres(prefs.getString("cierres", null))
                }.isFailure
            }
            var aviso by remember { mutableStateOf("") }
            fun guardar() {
                prefs.edit().putString("productos", JSONArray().also { a -> productos.forEach { a.put(JSONObject().put("nombre", it.nombre).put("precio", it.precio).put("stock", it.stock).put("foto", it.foto).put("descripcion", it.descripcion)) } }.toString())
                    .putString("deudas", JSONArray(deudas.map { deudaJson(it) }).toString())
                    .putString("herramientas", extras)
                    .putString("cierres", JSONArray(cierres.map { JSONObject(it) }).toString())
                    .apply()
            }
            LaunchedEffect(Unit) {
                if (!datosInvalidos && !prefs.getBoolean("catalogoDemo30", false)) {
                    val demo = iniciales()
                    val existentes = productos.map { p ->
                        val base = demo.find { it.nombre.equals(p.nombre, ignoreCase = true) }
                        if (base == null) p else p.copy(foto = p.foto ?: base.foto, descripcion = p.descripcion.ifBlank { base.descripcion })
                    }
                    productos = existentes + demo.filter { base -> existentes.none { it.nombre.equals(base.nombre, ignoreCase = true) } }
                    guardar()
                    prefs.edit().putBoolean("catalogoDemo30", true).apply()
                }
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
                                Triple("catalogo", "▤", "Catálogo"),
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
                        if (datosInvalidos) {
                            Text("No se pudieron leer los datos guardados. El registro está bloqueado para conservarlos.", color = MaterialTheme.colorScheme.error)
                            return@Column
                        }
                        formularios.SaveableStateProvider(pantalla) {
                        when (pantalla) {
                            "inicio" -> Portada(dinero(deudas.sumOf { it.saldo.toLong() }), productos.sumOf { it.stock }, favoritos, ::abrir)
                            in herramientas.keys -> Herramienta(pantalla, productos, extras, deudas.map { it.nombre to it.saldo }, { datos, stock ->
                                extras = datos
                                productos = stock
                                guardar()
                            }, { indice ->
                                deudaElegida = indice
                                formularios.removeState("clientes")
                                abrir("clientes")
                            })
                            "panel" -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                herramientas.forEach { (id, nombre) -> Accion(nombre, Verde) { abrir(id) } }
                                Text("Accesos de inicio (" + favoritos.size + "/3)")
                                accesos.forEach { (id, titulo) ->
                                    FilterChip(selected = id in favoritos, enabled = id in favoritos || favoritos.size < 3,
                                        onClick = {
                                            favoritos = if (id in favoritos) favoritos - id else favoritos + id
                                            prefs.edit().putString("favoritos",favoritos.joinToString(",")).apply()
                                        }, label = { Text(titulo) })
                                }
                            }
                            "mas" -> {
                                Text("Modo demo", style = MaterialTheme.typography.titleLarge)
                                Text("Los datos se guardan en este teléfono.")
                                var confirmar by remember { mutableStateOf(false) }
                                TextButton(onClick = { abrir("catalogo") }) { Text("Catálogo de productos") }
                                TextButton(onClick = { abrir("cierres") }) { Text("Historial de cierres") }
                                TextButton(onClick = { confirmar = true }) { Text("Reiniciar datos demo") }
                                if (confirmar) AlertDialog(
                                    onDismissRequest = { confirmar = false },
                                    title = { Text("¿Reiniciar los datos demo?") },
                                    text = { Text("Se perderán los fiados y cambios de stock de este teléfono.") },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            productos = iniciales()
                                            deudas = emptyList()
                                            extras = "[]"
                                            cierres.clear()
                                            listOf("fiado", "stock", "clientes").forEach(formularios::removeState)
                                            guardar()
                                            confirmar = false
                                            aviso = "Datos demo reiniciados"
                                        }) { Text("Reiniciar") }
                                    },
                                    dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } }
                                )
                            }
                            "catalogo" -> Catalogo(productos) { indice, producto ->
                                productos = if (indice == null) productos + producto else productos.mapIndexed { i, anterior -> if (i == indice) producto else anterior }
                                listOf("fiado", "stock", "produccion").forEach(formularios::removeState)
                                guardar()
                            }
                            "cierres" -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (cierres.isEmpty()) item { Text("Todavía no hay cierres guardados.") }
                                items(cierres.toList().asReversed()) { cierre ->
                                    val registro = JSONObject(cierre)
                                    Tarjeta(fecha(registro.getLong("fecha")), registro.getString("resumen"), Menta, Modifier.fillMaxWidth())
                                }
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
                            "fiado" -> NuevoFiado(productos.mapIndexed { i,p -> p.copy(stock = (p.stock - reservas[i]).coerceAtLeast(0)) }, onVolver = { pantalla = "inicio" }) { nombre, cantidades, foto ->
                                if (nombre.isBlank() || cantidades.none { it > 0 } ||
                                    cantidades.size != productos.size || cantidades.indices.any { cantidades[it] !in 0..(productos[it].stock - reservas[it]) }
                                ) return@NuevoFiado
                                val monto = cantidades.indices.sumOf { cantidades[it].toLong() * productos[it].precio }
                                if (monto !in 1L..Int.MAX_VALUE.toLong()) return@NuevoFiado
                                val total = monto.toInt()
                                productos = productos.mapIndexed { i, p -> p.copy(stock = p.stock - cantidades[i]) }
                                val detalle = productos.indices.filter { cantidades[it] > 0 }.joinToString("\n") { i ->
                                    productos[i].nombre + " × " + cantidades[i] + " · " + dinero(productos[i].precio) + " c/u"
                                }
                                deudas = deudas + Deuda(nombre, total, foto, detalle, System.currentTimeMillis())
                                formularios.removeState("fiado")
                                guardar()
                                aviso = "Fiado registrado: " + dinero(total)
                                pantalla = "inicio"
                            }
                            "clientes" -> Clientes(deudas, inicial = deudaElegida, onVolver = { pantalla = "inicio" }) { index, pago ->
                                val deuda = deudas.getOrNull(index)
                                if (deuda != null && pago in 1..deuda.saldo) {
                                    deudas = deudas.mapIndexed { i, d ->
                                        if (i == index) d.copy(saldo = d.saldo - pago, abonos = d.abonos + Abono(pago, System.currentTimeMillis())) else d
                                    }
                                    extras = JSONArray(registros(extras) + movimiento("Abono · " + deuda.nombre,pago.toLong(),"Sin especificar")).toString()
                                    guardar()
                                    deudaElegida = -1
                                    aviso = "Pago registrado: " + dinero(pago)
                                    pantalla = "inicio"
                                }
                            }
                            "stock" -> Stock(productos, onVolver = { pantalla = "inicio" }) { lineas ->
                                if (lineas.indices.any { lineas[it].restante < reservas[it] }) {
                                    aviso = "El restante debe cubrir los pedidos reservados"
                                    return@Stock
                                }
                                val resumen = resumenCierre(lineas)
                                productos = productos.mapIndexed { i, p -> p.copy(stock = lineas[i].restante) }
                                cierres.add(JSONObject().put("fecha", System.currentTimeMillis()).put("resumen", resumen).toString())
                                formularios.removeState("stock")
                                guardar()
                                aviso = "Cierre guardado · " + dinero(lineas.sumOf { it.importe })
                                pantalla = "inicio"
                            }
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
        "catalogo" -> "Catálogo"
        "cierres" -> "Historial de cierres"
        "panel" -> "Herramientas"
        else -> herramientas[pantalla] ?: "Marcianos Gómez"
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
private fun Portada(deuda: String, stock: Int, favoritos: List<String>, abrir: (String) -> Unit) {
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
        favoritos.forEachIndexed { i, id -> Accion(accesos.getValue(id), if(i==0) Naranja else Verde) { abrir(id) } }
        Accion("Herramientas del negocio", Verde) { abrir("panel") }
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
    var nombre by rememberSaveable { mutableStateOf("") }
    var foto by rememberSaveable { mutableStateOf<String?>(null) }
    val contexto = LocalContext.current
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val permiso = runCatching {
                contexto.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (permiso.isSuccess) foto = uri.toString()
        }
    }
    var cantidades by rememberSaveable { mutableStateOf(IntArray(productos.size)) }
    var consulta by rememberSaveable { mutableStateOf("") }
    val resultados = remember(productos, consulta) { productos.indices.filter { coincide(productos[it].nombre, consulta) } }
    Column(Modifier.fillMaxHeight()) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Column(Modifier.fillMaxWidth()) {
        FilledTonalButton(
            onClick = { galeria.launch(arrayOf("image/*")) },
            modifier = Modifier.align(Alignment.CenterHorizontally).size(88.dp),
            contentPadding = PaddingValues(8.dp),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = Menta, contentColor = Verde)
        ) {
            val imagen = foto
            if (imagen == null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📷")
                Text("Foto opcional")
            } else FotoMiniatura(imagen, 64)
        }
        OutlinedTextField(value = nombre, onValueChange = { nombre = it }, label = { Text("Nombre del cliente") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Productos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(consulta, { consulta = it }, label = { Text("Buscar producto") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        } }
        if (resultados.isEmpty()) item { Text("Sin productos para esta búsqueda") }
        items(resultados, key = { it }) { i ->
            val p = productos[i]
            Row(
                Modifier.fillMaxWidth().border(1.dp, Borde, Esquinas).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniProducto(p)
                Column(Modifier.weight(1f)) { Text(p.nombre); Text("${dinero(p.precio)} · stock ${p.stock}") }
                TextButton(enabled = cantidades[i] > 0, onClick = { cantidades = cantidades.copyOf().also { it[i]-- } }) { Text("−") }
                Text(cantidades[i].toString(), fontWeight = FontWeight.Bold)
                TextButton(enabled = cantidades[i] < p.stock, onClick = { cantidades = cantidades.copyOf().also { it[i]++ } }) { Text("+") }
            }
        }
        }
        val total = productos.indices.sumOf { productos[it].precio.toLong() * cantidades[it] }
        Tarjeta("Total", dinero(total), Durazno, Modifier.fillMaxWidth())
        Accion("✓  Guardar fiado", Naranja, nombre.isNotBlank() && total in 1L..Int.MAX_VALUE.toLong() && cantidades.indices.all { cantidades[it] in 0..productos[it].stock }) { onGuardar(nombre.trim(), cantidades.toList(), foto) }
        TextButton(onClick = onVolver) { Text("Volver") }
    }
}
@Composable private fun Clientes(deudas: List<Deuda>, inicial: Int, onVolver: () -> Unit, onPagar: (Int, Int) -> Unit) {
    var busqueda by rememberSaveable { mutableStateOf("") }
    var seleccionado by rememberSaveable { mutableIntStateOf(inicial) }
    var monto by rememberSaveable { mutableStateOf("") }
    Column {
        Text("Clientes y pagos", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(busqueda, { busqueda = it; seleccionado = -1; monto = "" },
            label = { Text("Buscar cliente") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        val visibles = deudas.indices.filter { deudas[it].nombre.contains(busqueda.trim(), ignoreCase = true) }
        val pendiente = visibles.sumOf { deudas[it].saldo.toLong() }
        Text("Saldo de la selección: " + dinero(pendiente))
        if (visibles.isEmpty()) Text(if (deudas.isEmpty()) "Aún no hay fiados registrados." else "Sin coincidencias.")
        LazyColumn(Modifier.weight(1f)) {
            items(visibles, key = { it }) { i ->
                val d = deudas[i]
                d.foto?.let { FotoMiniatura(it, 40) }
                TextButton(onClick = { seleccionado = i; monto = "" }) { Text(d.nombre + " · " + (if (d.saldo == 0) "Pagado" else dinero(d.saldo)) + (d.fecha?.let { " · " + fecha(it) } ?: "")) }
                if (seleccionado == i) {
                    d.fecha?.let { Text(fecha(it)) }
                    Text(d.detalle ?: "Fiado anterior sin detalle de productos")
                    d.abonos.forEach { Text("Abono " + dinero(it.centimos) + " · " + fecha(it.fecha)) }
                    if (d.saldo > 0) {
                    OutlinedTextField(value = monto, onValueChange = { monto = it }, label = { Text("Pago en soles, ej. 2.50") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    val centimos = try { java.math.BigDecimal(monto.trim().replace(',', '.')).movePointRight(2).intValueExact() } catch (_: Exception) { 0 }
                    Button(onClick = { onPagar(i, centimos) }, enabled = centimos > 0 && centimos <= d.saldo) { Text("Registrar pago") }
                    }
                }
            }
        }
        TextButton(onClick = onVolver) { Text("Volver") }
    }
}
@Composable
private fun Stock(productos: List<Producto>, onVolver: () -> Unit, onGuardar: (List<LineaCierre>) -> Unit) {
    var borrador by rememberSaveable {
        mutableStateOf(productos.flatMap { listOf(it.stock.toString(), "0", "0") }.toTypedArray())
    }
    var revisar by rememberSaveable { mutableStateOf(false) }
    val lineas = productos.mapIndexed { i, p ->
        val cantidades = (0..2).map { borrador[i * 3 + it].toIntOrNull() }
        if (cantidades.any { it == null || it !in 0..p.stock } || cantidades.filterNotNull().sum() > p.stock) null
        else LineaCierre(p.nombre, p.stock, cantidades[0]!!, cantidades[1]!!, cantidades[2]!!, p.precio)
    }
    val validas = lineas.filterNotNull()
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Stock actual", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("El stock disponible ya descuenta los fiados.")
        productos.forEachIndexed { i, p ->
            Surface(shape = Esquinas, color = Menta) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.nombre + " · " + p.stock + " disponibles", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Sobran", "Merma", "Regalos").forEachIndexed { j, etiqueta ->
                            val campo = i * 3 + j
                            OutlinedTextField(
                                borrador[campo], { valor ->
                                    borrador = borrador.copyOf().also { it[campo] = valor }
                                },
                                modifier = Modifier.weight(1f), singleLine = true,
                                label = { Text(etiqueta) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                isError = lineas[i] == null
                            )
                        }
                    }
                    if (lineas[i] == null) Text(
                        "Ingresa enteros desde cero. La suma no puede superar " + p.stock + ".",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        Accion("Revisar cierre", Naranja, validas.size == productos.size) { revisar = true }
        TextButton(onClick = onVolver) { Text("Volver") }
    }
    if (revisar && validas.size == productos.size) AlertDialog(
        onDismissRequest = { revisar = false },
        title = { Text("Venta al contado estimada") },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                Text(resumenCierre(validas))
            }
        },
        confirmButton = { TextButton(onClick = { revisar = false; onGuardar(validas) }) { Text("Confirmar cierre") } },
        dismissButton = { TextButton(onClick = { revisar = false }) { Text("Editar conteo") } }
    )
}

private fun resumenCierre(lineas: List<LineaCierre>): String =
    lineas.joinToString("\n\n", postfix = "\n\nTotal estimado: " + dinero(lineas.sumOf { it.importe })) {
        it.nombre + " · " + it.contado + " al contado · " + dinero(it.importe) +
            "\nDisponibles: " + it.anterior + " · Sobrantes: " + it.restante +
            " · Merma: " + it.merma + " · Regalos: " + it.regalo
    }

private fun iniciales() = listOf(
    Producto("Fresa", 250, 50, "demo/sabor0.jpg", "Fresa licuada con un toque de limón."),
    Producto("Maracuyá", 250, 50, "demo/sabor1.jpg", "Pulpa de maracuyá de sabor intenso y ácido."),
    Producto("Coco", 250, 30, "demo/sabor2.jpg", "Coco rallado en una base cremosa."),
    Producto("Mango", 250, 20, "demo/sabor3.jpg", "Pulpa de mango maduro de textura suave."),
    Producto("Piña", 250, 20, "demo/sabor4.jpg", "Piña triturada con pequeños trozos de fruta."),
    Producto("Plátano", 250, 20, "demo/sabor5.jpg", "Plátano maduro batido hasta quedar cremoso."),
    Producto("Arándano", 250, 20, "demo/sabor6.jpg", "Arándanos licuados de sabor ligeramente ácido."),
    Producto("Frambuesa", 250, 20, "demo/sabor7.jpg", "Frambuesa con su toque ácido característico."),
    Producto("Durazno", 250, 20, "demo/sabor8.jpg", "Durazno de pulpa suave y aroma delicado."),
    Producto("Sandía", 250, 20, "demo/sabor9.jpg", "Sandía licuada de sabor ligero y fresco."),
    Producto("Limón", 250, 20, "demo/sabor10.jpg", "Jugo de limón con un toque de ralladura."),
    Producto("Naranja", 250, 20, "demo/sabor11.jpg", "Jugo de naranja dulce con pulpa."),
    Producto("Mandarina", 250, 20, "demo/sabor12.jpg", "Mandarina de aroma cítrico y sabor suave."),
    Producto("Melón", 250, 20, "demo/sabor13.jpg", "Melón maduro de dulzor delicado."),
    Producto("Uva", 250, 20, "demo/sabor14.jpg", "Uvas moradas de sabor afrutado."),
    Producto("Chocolate", 250, 20, "demo/sabor15.jpg", "Cacao en una base cremosa de leche."),
    Producto("Vainilla", 250, 20, "demo/sabor16.jpg", "Leche con vainilla de aroma delicado."),
    Producto("Café", 250, 20, "demo/sabor17.jpg", "Café con leche de sabor tostado."),
    Producto("Manjar", 250, 20, "demo/sabor18.jpg", "Manjar blanco de sabor acaramelado."),
    Producto("Galleta", 250, 20, "demo/sabor19.jpg", "Galletas de cacao trituradas con crema."),
    Producto("Lúcuma", 250, 20, "demo/sabor20.jpg", "Pulpa de lúcuma con un toque de leche."),
    Producto("Palta", 250, 20, "demo/sabor21.jpg", "Palta madura de textura sedosa."),
    Producto("Chirimoya", 250, 20, "demo/sabor22.jpg", "Chirimoya de pulpa dulce y cremosa."),
    Producto("Guayaba", 250, 20, "demo/sabor23.jpg", "Guayaba rosada de aroma tropical."),
    Producto("Mora", 250, 20, "demo/sabor24.jpg", "Moras maduras con un punto de acidez."),
    Producto("Fresa con leche", 250, 20, "demo/sabor25.jpg", "Fresas batidas con leche para un acabado cremoso."),
    Producto("Plátano con chocolate", 250, 20, "demo/sabor26.jpg", "Plátano maduro combinado con cacao."),
    Producto("Coco con piña", 250, 20, "demo/sabor27.jpg", "Piña tropical mezclada con coco rallado."),
    Producto("Mango con maracuyá", 250, 20, "demo/sabor28.jpg", "Mango dulce con el toque ácido del maracuyá."),
    Producto("Frutos rojos", 250, 20, "demo/sabor29.jpg", "Mezcla de fresa, mora y frambuesa.")
)

private fun objetos(raw: String): List<JSONObject> {
    val array = JSONArray(raw)
    return (0 until array.length()).map { array.getJSONObject(it) }
}

private fun leerProductos(raw: String?): List<Producto> = raw?.let(::objetos)?.map {
    Producto(it.getString("nombre"), it.getInt("precio"), it.getInt("stock"), if (it.isNull("foto")) null else it.getString("foto"), it.optString("descripcion"))
} ?: iniciales()

private fun leerDeudas(raw: String?): List<Deuda> = raw?.let(::objetos)?.map {
    Deuda(
        it.getString("nombre"),
        it.getInt("saldo"),
        if (it.isNull("foto")) null else it.getString("foto"),
        if (it.isNull("detalle")) null else it.getString("detalle"),
        if (it.isNull("fecha")) null else it.getLong("fecha"),
        it.optJSONArray("abonos")?.let { movimientos ->
            (0 until movimientos.length()).map { i ->
                val abono = movimientos.getJSONObject(i)
                Abono(abono.getInt("centimos"), abono.getLong("fecha"))
            }
        }.orEmpty()
    )
}.orEmpty()

private fun deudaJson(deuda: Deuda): JSONObject = JSONObject()
    .put("nombre", deuda.nombre)
    .put("saldo", deuda.saldo)
    .put("foto", deuda.foto)
    .put("detalle", deuda.detalle)
    .put("fecha", deuda.fecha)
    .put("abonos", JSONArray(deuda.abonos.map { JSONObject().put("centimos", it.centimos).put("fecha", it.fecha) }))

private fun leerCierres(raw: String?): List<String> = raw?.let(::objetos)?.map {
    it.getLong("fecha")
    it.getString("resumen")
    it.toString()
}.orEmpty()

@Composable
private fun FotoMiniatura(uri: String, lado: Int) {
    AndroidView(
        factory = { context -> ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
        update = { view -> view.setImageURI(Uri.parse(uri)) },
        modifier = Modifier.size(lado.dp).clip(CircleShape)
    )
}
