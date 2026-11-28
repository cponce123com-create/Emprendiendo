package pe.emprendiendo.app

import android.os.Bundle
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
private data class Deuda(val nombre: String, val saldo: Int)
private fun dinero(c: Int) = String.format(Locale("es", "PE"), "S/ %.2f", c / 100.0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("demo", MODE_PRIVATE)
        setContent {
            var productos by remember { mutableStateOf(leerProductos(prefs.getString("productos", null))) }
            var deudas by remember { mutableStateOf(leerDeudas(prefs.getString("deudas", null))) }
            var pantalla by remember { mutableStateOf("inicio") }
            var aviso by remember { mutableStateOf("") }
            fun guardar() {
                prefs.edit().putString("productos", JSONArray().also { a -> productos.forEach { a.put(JSONObject().put("nombre", it.nombre).put("precio", it.precio).put("stock", it.stock)) } }.toString())
                    .putString("deudas", JSONArray().also { a -> deudas.forEach { a.put(JSONObject().put("nombre", it.nombre).put("saldo", it.saldo)) } }.toString()).apply()
            }
            MaterialTheme {
                Scaffold(topBar = { TopAppBarDemo() }) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                        if (aviso.isNotEmpty()) { Text(aviso, color = MaterialTheme.colorScheme.primary); Spacer(Modifier.height(8.dp)) }
                        when (pantalla) {
                            "inicio" -> {
                                Text("Mi tienda", style = MaterialTheme.typography.headlineMedium)
                                Text("MODO DEMO · Información guardada solo en este teléfono")
                                Spacer(Modifier.height(16.dp))
                                Text("Por cobrar: ${dinero(deudas.sumOf { it.saldo })}", style = MaterialTheme.typography.titleLarge)
                                Text("Productos disponibles: ${productos.sumOf { it.stock }}")
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = { aviso = ""; pantalla = "fiado" }, modifier = Modifier.fillMaxWidth()) { Text("Nuevo fiado") }
                                Button(onClick = { aviso = ""; pantalla = "clientes" }, modifier = Modifier.fillMaxWidth()) { Text("Clientes y pagos") }
                                Button(onClick = { aviso = ""; pantalla = "stock" }, modifier = Modifier.fillMaxWidth()) { Text("Contar stock") }
                                TextButton(onClick = { productos = iniciales(); deudas = emptyList(); guardar(); aviso = "Datos demo reiniciados" }) { Text("Reiniciar datos demo") }
                            }
                            "fiado" -> NuevoFiado(productos, onVolver = { pantalla = "inicio" }) { nombre, cantidades ->
                                val total = cantidades.indices.sumOf { cantidades[it] * productos[it].precio }
                                productos = productos.mapIndexed { i, p -> p.copy(stock = p.stock - cantidades[i]) }
                                deudas = deudas + Deuda(nombre, total)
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun TopAppBarDemo() { TopAppBar(title = { Text("Emprendiendo · Demo") }) }
@Composable private fun NuevoFiado(productos: List<Producto>, onVolver: () -> Unit, onGuardar: (String, List<Int>) -> Unit) {
    var nombre by remember { mutableStateOf("") }
    val cantidades = remember { mutableStateListOf(*Array(productos.size) { 0 }) }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("Nuevo fiado", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(value = nombre, onValueChange = { nombre = it }, label = { Text("Nombre del cliente") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        productos.forEachIndexed { i, p ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) { Text(p.nombre); Text("${dinero(p.precio)} · stock ${p.stock}") }
                TextButton(onClick = { if (cantidades[i] > 0) cantidades[i]-- }) { Text("−") }
                Text("${cantidades[i]}", modifier = Modifier.padding(top = 14.dp))
                TextButton(onClick = { if (cantidades[i] < p.stock) cantidades[i]++ }) { Text("+") }
            }
        }
        Text("Total: ${dinero(productos.indices.sumOf { productos[it].precio * cantidades[it] })}")
        Button(onClick = { onGuardar(nombre.trim(), cantidades.toList()) }, enabled = nombre.isNotBlank() && cantidades.any { it > 0 }, modifier = Modifier.fillMaxWidth()) { Text("Guardar fiado") }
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
                TextButton(onClick = { seleccionado = i; monto = "" }) { Text("${d.nombre} · Pendiente ${dinero(d.saldo)}") }
                if (seleccionado == i) {
                    OutlinedTextField(value = monto, onValueChange = { monto = it }, label = { Text("Pago en soles, ej. 2.50") }, singleLine = true)
                    val centimos = try { java.math.BigDecimal(monto).movePointRight(2).intValueExact() } catch (_: Exception) { 0 }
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
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("Contar stock", style = MaterialTheme.typography.headlineSmall)
        Text("Ingresa lo que queda. Los fiados ya se descontaron.")
        productos.forEachIndexed { i, p -> OutlinedTextField(value = valores[i], onValueChange = { valores[i] = it }, label = { Text("${p.nombre} · disponible ${p.stock}") }, singleLine = true) }
        Button(onClick = { onGuardar(numeros.map { it!! }) }, enabled = numeros.indices.all { numeros[it] != null && numeros[it]!! in 0..productos[it].stock }) { Text("Guardar conteo") }
        TextButton(onClick = onVolver) { Text("Volver") }
    }
}
private fun iniciales() = listOf(Producto("Fresa", 250, 50), Producto("Maracuyá", 250, 50), Producto("Coco", 250, 30))
private fun leerProductos(raw: String?): List<Producto> = try { if (raw == null) iniciales() else JSONArray(raw).let { a -> (0 until a.length()).map { a.getJSONObject(it).let { p -> Producto(p.getString("nombre"), p.getInt("precio"), p.getInt("stock")) } } } } catch (_: Exception) { iniciales() }
private fun leerDeudas(raw: String?): List<Deuda> = try { if (raw == null) emptyList() else JSONArray(raw).let { a -> (0 until a.length()).map { a.getJSONObject(it).let { d -> Deuda(d.getString("nombre"), d.getInt("saldo")) } } } } catch (_: Exception) { emptyList() }
