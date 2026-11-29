package pe.emprendiendo.app

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Date
import java.math.RoundingMode

internal val herramientas = linkedMapOf("pedidos" to "Pedidos y cotizaciones", "caja" to "Caja y gastos", "costos" to "Costos y precios", "compras" to "Lista de compras", "agenda" to "Agenda de cobros")
internal val accesos = herramientas + mapOf("fiado" to "Nuevo fiado", "stock" to "Contar stock", "produccion" to "Agregar producción", "insumos" to "Insumos")
private fun soles(c: Long) = "S/ " + c.toBigDecimal().movePointLeft(2).setScale(2).toPlainString()
private fun moneda(s: String) = runCatching { s.replace(',', '.').toBigDecimal().movePointRight(2).longValueExact() }.getOrNull()?.takeIf { it in 0..99999999999L }
internal fun hoy() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
private fun fechaValida(s: String) = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.run { format(parse(s)!!) == s } }.getOrDefault(false)
internal fun registros(raw: String): List<JSONObject> = JSONArray(raw).let { a -> List(a.length()) { a.getJSONObject(it) } }
internal fun movimiento(texto: String, monto: Long, medio: String) = JSONObject().put("tipo","caja").put("nombre",texto).put("monto",monto).put("medio",medio).put("dia",hoy())
@Composable private fun Campo(valor: String, etiqueta: String, cambiar: (String)->Unit) {
    OutlinedTextField(valor, cambiar, Modifier.fillMaxWidth(), label = { Text(etiqueta) }, singleLine = true)
}
@Composable private fun Medio(valor: String, cambiar: (String)->Unit) {
    Row { listOf("Efectivo","Yape","Plin").forEach { FilterChip(selected = valor == it, onClick = { cambiar(it) }, label = { Text(it) }) } }
}
@Composable internal fun Herramienta(
    pagina: String, productos: List<Producto>, datos: String, clientes: List<Pair<String,Int>>,
    aplicar: (String,List<Producto>)->Unit, cobrar: (Int)->Unit
) {
    val filas = remember(datos) { registros(datos) }
    val reservado = remember(filas, productos.size) {
        val confirmados = filas.filter { it.optString("estado") == "Confirmado" }
        productos.indices.map { i -> confirmados.sumOf { it.getJSONObject("lineas").optInt(i.toString()) } }
    }
    val ctx = LocalContext.current
    fun compartir(texto: String) { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,texto),"Compartir")) }
    fun registrar(nuevas: List<JSONObject>, stock: List<Producto> = productos) = aplicar(JSONArray(nuevas).toString(), stock)
    var nombre by rememberSaveable { mutableStateOf("") }
    var monto by rememberSaveable { mutableStateOf("") }
    var dia by rememberSaveable { mutableStateOf(hoy()) }
    var medio by rememberSaveable { mutableStateOf("Efectivo") }
    var aviso by rememberSaveable { mutableStateOf("") }
    var filtro by rememberSaveable { mutableStateOf("") }
    var rendimiento by rememberSaveable { mutableStateOf("") }
    var precio by rememberSaveable { mutableStateOf("") }
    var lotes by rememberSaveable { mutableStateOf("1") }
    var contado by rememberSaveable { mutableStateOf("") }
    var apertura by rememberSaveable { mutableStateOf("") }
    var disponible by rememberSaveable { mutableStateOf("") }
    var negativa by rememberSaveable { mutableStateOf(true) }
    var carrito by rememberSaveable { mutableStateOf("{}") }
    val cantidades = remember(carrito) { JSONObject(carrito) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
        if (aviso.isNotEmpty()) item { Text(aviso) }
        when (pagina) {
            "pedidos" -> {
                item {
                    Campo(nombre,"Cliente") { nombre = it }
                    Campo(dia,"Entrega (AAAA-MM-DD)") { dia = it }
                    Campo(filtro,"Buscar producto") { filtro = it }
                }
                val indices = productos.indices.filter { coincide(productos[it].nombre,filtro) }
                items(indices) { i ->
                    val p = productos[i]
                    Row {
                        Text(p.nombre + " · " + soles(p.precio.toLong()), Modifier.weight(1f))
                        val n = cantidades.optInt(i.toString())
                        TextButton(enabled=n>0,onClick={ carrito=JSONObject(carrito).put(i.toString(),n-1).toString() }) { Text("−") }
                        Text(n.toString())
                        TextButton(enabled=n<10000,onClick={ carrito=JSONObject(carrito).put(i.toString(),n+1).toString() }) { Text("+") }
                    }
                }
                item {
                    val lineas = productos.indices.filter { cantidades.optInt(it.toString())>0 }
                    val total = lineas.sumOf { productos[it].precio.toLong()*cantidades.getInt(it.toString()) }
                    Button(enabled=nombre.isNotBlank() && fechaValida(dia) && total>0,onClick={
                        val detalle=lineas.joinToString("\n") { productos[it].nombre+" × "+cantidades.getInt(it.toString())+" · "+soles(productos[it].precio.toLong())+" c/u" }
                        registrar(filas+JSONObject().put("tipo","pedido").put("nombre",nombre.trim()).put("dia",dia).put("estado","Cotización").put("total",total).put("lineas",JSONObject(carrito)).put("detalle",detalle).put("adelanto",0))
                        carrito="{}"; nombre=""; aviso="Cotización guardada"
                    }) { Text("Guardar cotización · "+soles(total)) }
                    Campo(monto,"Adelanto al confirmar (opcional)") { monto=it }
                    Medio(medio) { medio=it }
                }
                items(filas.indices.filter { filas[it].getString("tipo")=="pedido" }.reversed()) { idx ->
                    val p=filas[idx]
                    val estado=p.getString("estado")
                    val total=p.getLong("total")
                    val saldo=total-p.getLong("adelanto")
                    Card { Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(p.getString("nombre")+" · "+estado,style=MaterialTheme.typography.titleMedium)
                        Text(p.getString("dia")+" · "+soles(total))
                        Text(p.getString("detalle"))
                        if(estado=="Confirmado") Text("Saldo: "+soles(saldo))
                        TextButton(onClick={ compartir(p.getString("nombre")+" · "+estado+"\nEntrega: "+p.getString("dia")+"\n"+p.getString("detalle")+"\nTotal: "+soles(total)) }) { Text("Compartir") }
                        if(estado!="Entregado") Button(onClick={
                            val confirmar=estado=="Cotización"
                            val pago=if(confirmar) moneda(monto.ifBlank { "0" }) else saldo
                            val lineas=p.getJSONObject("lineas")
                            if(pago==null || pago>saldo) aviso="Revisa el adelanto"
                            else if(confirmar && productos.indices.any { lineas.optInt(it.toString()) > productos[it].stock - reservado[it] }) aviso="Stock insuficiente para reservar"
                            else if(!confirmar && productos.indices.any { lineas.optInt(it.toString())>productos[it].stock }) aviso="Stock insuficiente para la entrega"
                            else {
                                val actualizado=JSONObject(p.toString()).put("estado",if(confirmar) "Confirmado" else "Entregado")
                                if(confirmar) actualizado.put("adelanto",pago)
                                val lista=filas.toMutableList()
                                lista[idx]=actualizado
                                if(pago>0) lista.add(movimiento((if(confirmar) "Adelanto · " else "Entrega · ")+p.getString("nombre"),pago,medio))
                                registrar(lista,if(confirmar) productos else productos.mapIndexed { i, art -> art.copy(stock=art.stock-lineas.optInt(i.toString())) })
                                monto=""; aviso=if(confirmar) "Pedido confirmado" else "Entrega y cobro registrados"
                            }
                        }) { Text(if(estado=="Cotización") "Confirmar pedido" else "Entregar y cobrar "+soles(saldo)) }
                    } }
                }
            }
            "caja" -> {
                val movimientos=filas.filter { it.getString("tipo")=="caja" && it.getString("dia")==dia }
                item {
                    Campo(dia,"Fecha de consulta (AAAA-MM-DD)") { dia=it }
                    Text("Neto registrado: "+soles(movimientos.sumOf { it.getLong("monto") }),style=MaterialTheme.typography.titleLarge)
                    listOf("Efectivo","Yape","Plin","Sin especificar").forEach { canal ->
                        val neto = movimientos.filter { it.getString("medio")==canal }.sumOf { it.getLong("monto") }
                        if(neto != 0L) Text(canal+" · "+soles(neto))
                    }
                    Campo(apertura,"Efectivo inicial para comparar (S/)") { apertura=it }
                    Campo(contado,"Efectivo contado (S/)") { contado=it }
                    val inicial = moneda(apertura)
                    val real = moneda(contado)
                    if(inicial!=null && real!=null) {
                        val efectivo = movimientos.filter { it.getString("medio")=="Efectivo" }.sumOf { it.getLong("monto") }
                        Text("Diferencia de efectivo: "+soles(real-inicial-efectivo))
                    }
                    Row { listOf(true to "Gasto",false to "Ingreso").forEach { (n,t) -> FilterChip(selected=negativa==n,onClick={negativa=n},label={Text(t)}) } }
                    Campo(nombre,"Concepto") { nombre=it }
                    Campo(monto,"Importe en soles") { monto=it }
                    Medio(medio) { medio=it }
                    val importe=moneda(monto)?:0L
                    Button(enabled=importe>0 && nombre.isNotBlank() && fechaValida(dia),onClick={
                        registrar(filas+movimiento(nombre.trim(),if(negativa) -importe else importe,medio).put("dia",dia)); monto=""; nombre=""
                    }) { Text("Guardar movimiento") }
                }
                items(movimientos.reversed()) { Text(it.getString("nombre")+" · "+it.getString("medio")+" · "+soles(it.getLong("monto"))) }
            }
            "costos" -> item {
                Campo(monto,"Costo total del lote (S/)") { monto=it }
                Campo(rendimiento,"Unidades obtenidas") { rendimiento=it }
                Campo(precio,"Precio de venta (S/)") { precio=it }
                val costo=moneda(monto)
                val unidades=rendimiento.toIntOrNull()?:0
                if(costo!=null && unidades>0) {
                    val unitario=costo.toBigDecimal().movePointLeft(2).divide(unidades.toBigDecimal(),4,RoundingMode.HALF_UP)
                    Text("Costo por unidad: S/ "+unitario.setScale(2,RoundingMode.HALF_UP))
                    moneda(precio)?.let { Text("Margen por unidad: S/ "+(it.toBigDecimal().movePointLeft(2)-unitario).setScale(2,RoundingMode.HALF_UP)) }
                }
            }
            "compras" -> {
                item {
                    Campo(nombre,"Insumo o producto (incluye la unidad)") { nombre=it }
                    Campo(lotes,"Lotes a preparar") { lotes=it }
                    Campo(monto,"Cantidad necesaria por lote") { monto=it }
                    Campo(disponible,"Cantidad disponible") { disponible=it }
                    val falta=(monto.replace(',','.').toBigDecimalOrNull()?:java.math.BigDecimal.ZERO)*(lotes.toIntOrNull()?:0).toBigDecimal()-(disponible.replace(',','.').toBigDecimalOrNull()?:java.math.BigDecimal.ZERO)
                    Button(enabled=nombre.isNotBlank() && (lotes.toIntOrNull()?:0) in 1..10000 && falta.signum()>0 && (disponible.replace(',','.').toBigDecimalOrNull()?.signum()?:-1)>=0,onClick={
                        registrar(filas+JSONObject().put("tipo","compra").put("nombre",nombre.trim()).put("cantidad",falta.toPlainString()).put("listo",false)); nombre=""; monto=""; disponible=""
                    }) { Text("Añadir faltante") }
                }
                items(filas.indices.filter { filas[it].getString("tipo")=="compra" }) { i ->
                    val p=filas[i]
                    Row { Checkbox(p.getBoolean("listo"),{ listo -> registrar(filas.mapIndexed { j,obj -> if(i==j) JSONObject(obj.toString()).put("listo",listo) else obj }) }); Text(p.getString("nombre")+" · "+p.getString("cantidad")) }
                }
            }
            "agenda" -> {
                item { Campo(dia,"Fecha de cobro (AAAA-MM-DD)") { dia=it }; Campo(filtro,"Buscar cliente") { filtro=it } }
                val fechas=filas.filter { it.getString("tipo")=="vencimiento" }.associate { it.getInt("indice") to it.getString("dia") }
                items(clientes.indices.filter { clientes[it].second>0 && coincide(clientes[it].first,filtro) }.sortedBy { fechas[it]?:"9999" }) { i ->
                    val (n,s)=clientes[i]
                    val fecha=fechas[i]
                    Card { Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(n+" · "+soles(s.toLong()),style=MaterialTheme.typography.titleMedium)
                        Text(when { fecha==null -> "Sin fecha acordada"; fecha<hoy() -> "Vencido · "+fecha; fecha==hoy() -> "Cobrar hoy"; else -> fecha })
                        TextButton(enabled=fechaValida(dia),onClick={ registrar(filas.filterNot { it.getString("tipo")=="vencimiento" && it.getInt("indice")==i }+JSONObject().put("tipo","vencimiento").put("indice",i).put("dia",dia)) }) { Text("Programar cobro") }
                        Row { TextButton(onClick={ cobrar(i) }) { Text("Registrar pago") }; TextButton(onClick={ compartir("Hola, "+n+". Tu saldo pendiente es "+soles(s.toLong())+(fecha?.let { ". Fecha acordada: "+it }?:".") ) }) { Text("Recordar") } }
                    } }
                }
            }
        }
    }
}
