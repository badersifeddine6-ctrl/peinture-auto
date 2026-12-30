package fr.peintureauto.stock

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Ink = Color(0xFF252820)
private val Muted = Color(0xFF77796F)
private val Paper = Color(0xFFF7F5F1)
private val Orange = Color(0xFFD85B32)
private val Green = Color(0xFF4B7257)
private val LightGreen = Color(0xFFE7EEE6)
private val LightOrange = Color(0xFFF7E8E1)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = InventoryDatabase.get(this).inventoryDao()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Orange,
                    onPrimary = Color.White,
                    secondary = Green,
                    background = Paper,
                    surface = Color.White,
                    onSurface = Ink,
                    onBackground = Ink
                )
            ) {
                InventoryScreen(
                    dao = dao,
                    onInvoice = { client, product, quantity, uri ->
                        lifecycleScope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    InvoicePdf.write(this@MainActivity, uri, client, product, quantity)
                                }
                            }
                                .onSuccess { toast("Facture PDF enregistrée.") }
                                .onFailure { toast("Création du PDF impossible : ${it.message ?: "erreur inconnue"}") }
                        }
                    }
                )
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}

private enum class AppTab(val label: String) {
    STOCK("Stock"),
    MOVEMENTS("Mouvements"),
    INVOICE("Facture")
}

@Composable
private fun InventoryScreen(
    dao: InventoryDao,
    onInvoice: (String, Product, Int, android.net.Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val products by dao.observeProducts().collectAsState(initial = emptyList())
    val movements by dao.observeMovements().collectAsState(initial = emptyList())
    var tab by remember { mutableStateOf(AppTab.STOCK) }
    var editor by remember { mutableStateOf<Product?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var movementRequest by remember { mutableStateOf<Pair<Product, String>?>(null) }
    var invoiceRequest by remember { mutableStateOf(false) }
    var invoiceInProgress by remember { mutableStateOf<Triple<String, Product, Int>?>(null) }
    var pendingReminder by remember { mutableStateOf<Product?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val request = invoiceInProgress
        if (uri != null && request != null) onInvoice(request.first, request.second, request.third, uri)
        invoiceInProgress = null
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val product = pendingReminder
        pendingReminder = null
        if (granted && product != null) {
            ReplenishmentReminder.schedule(context, product)
            Toast.makeText(context, "Rappel programmé pour demain.", Toast.LENGTH_SHORT).show()
        } else if (!granted) {
            Toast.makeText(context, "Autorisez les notifications pour recevoir les rappels.", Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        containerColor = Paper,
        floatingActionButton = {
            if (tab == AppTab.STOCK) {
                FloatingActionButton(
                    onClick = {
                        editor = null
                        showEditor = true
                    },
                    containerColor = Ink,
                    contentColor = Color.White,
                    shape = CircleShape
                ) {
                    Text("+", fontSize = 28.sp, fontWeight = FontWeight.Light)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ATELIER • GESTION", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Peinture Auto", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
                Surface(color = LightGreen, shape = CircleShape, modifier = Modifier.size(44.dp)) {
                    Text(
                        "PA",
                        modifier = Modifier.padding(top = 13.dp),
                        color = Green,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard(
                    modifier = Modifier.weight(1f),
                    label = "Références",
                    value = products.size.toString(),
                    accent = Ink
                )
                SummaryCard(
                    modifier = Modifier.weight(1f),
                    label = "À réapprovisionner",
                    value = products.count { it.quantity <= it.minimumQuantity }.toString(),
                    accent = if (products.any { it.quantity <= it.minimumQuantity }) Orange else Green
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTab.entries.forEach { item ->
                    val selected = item == tab
                    Surface(
                        onClick = { tab = item },
                        shape = RoundedCornerShape(24.dp),
                        color = if (selected) Ink else Color.Transparent
                    ) {
                        Text(
                            item.label,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            color = if (selected) Color.White else Muted,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            when (tab) {
                AppTab.STOCK -> StockList(
                    products = products,
                    onEdit = { product -> editor = product; showEditor = true },
                    onMovement = { product, type -> movementRequest = product to type },
                    onReminder = { product ->
                        if (Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            pendingReminder = product
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            ReplenishmentReminder.schedule(context, product)
                            Toast.makeText(context, "Rappel programmé pour demain.", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                AppTab.MOVEMENTS -> MovementList(movements)
                AppTab.INVOICE -> InvoicePanel(products, onCreate = { invoiceRequest = true })
            }
        }
    }

    if (showEditor) {
        ProductEditorDialog(
            initial = editor,
            onDismiss = { showEditor = false },
            onSave = { product ->
                scope.launch {
                    runCatching {
                        if (product.id == 0L) dao.insertProduct(product) else dao.updateProduct(product)
                    }.onSuccess {
                        showEditor = false
                        if (product.quantity > product.minimumQuantity) {
                            ReplenishmentReminder.cancel(context, product.id)
                        }
                        Toast.makeText(context, "Produit enregistré.", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        errorMessage = "Enregistrement impossible : ${it.message ?: "erreur inconnue"}"
                    }
                }
            },
            onDelete = if (editor != null) {
                {
                    scope.launch {
                        runCatching { dao.deleteProduct(editor!!.id) }
                            .onSuccess {
                                ReplenishmentReminder.cancel(context, editor!!.id)
                                showEditor = false
                            }
                            .onFailure { errorMessage = "Suppression impossible : ${it.message ?: "erreur inconnue"}" }
                    }
                }
            } else null
        )
    }

    movementRequest?.let { (product, type) ->
        MovementDialog(
            product = product,
            type = type,
            onDismiss = { movementRequest = null },
            onConfirm = { quantity ->
                scope.launch {
                    runCatching { dao.recordMovement(product, type, quantity) }
                        .onSuccess {
                            movementRequest = null
                            if (type == "ENTRÉE" && product.quantity + quantity > product.minimumQuantity) {
                                ReplenishmentReminder.cancel(context, product.id)
                            }
                            Toast.makeText(context, "Mouvement de stock enregistré.", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            errorMessage = it.message ?: "Mouvement de stock impossible."
                        }
                }
            }
        )
    }

    if (invoiceRequest) {
        InvoiceDialog(
            products = products,
            onDismiss = { invoiceRequest = false },
            onGenerate = { client, product, quantity ->
                invoiceRequest = false
                invoiceInProgress = Triple(client, product, quantity)
                pdfLauncher.launch("facture-${System.currentTimeMillis()}.pdf")
            }
        )
    }

    errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("Une erreur est survenue") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { errorMessage = null }) { Text("Fermer") } }
        )
    }
}

@Composable
private fun SummaryCard(modifier: Modifier, label: String, value: String, accent: Color) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = accent)
            Spacer(Modifier.height(2.dp))
            Text(label, fontSize = 11.sp, color = Muted, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun StockList(
    products: List<Product>,
    onEdit: (Product) -> Unit,
    onMovement: (Product, String) -> Unit,
    onReminder: (Product) -> Unit
) {
    if (products.isEmpty()) {
        EmptyState("Votre stock est vide", "Ajoutez vos peintures, apprêts et fournitures avec le bouton +.")
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        items(products, key = { it.id }) { product ->
            val lowStock = product.quantity <= product.minimumQuantity
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(15.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(product.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
                            Text(
                                listOf(product.category, product.reference.takeIf(String::isNotBlank)?.let { "Réf. $it" })
                                    .filterNotNull().joinToString("  •  "),
                                fontSize = 12.sp,
                                color = Muted
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${product.quantity}", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = if (lowStock) Orange else Green)
                            Text("seuil ${product.minimumQuantity}", fontSize = 10.sp, color = Muted)
                        }
                    }
                    if (lowStock) {
                        Spacer(Modifier.height(10.dp))
                        Surface(color = LightOrange, shape = RoundedCornerShape(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Stock faible", color = Orange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                TextButton(onClick = { onReminder(product) }) { Text("Rappeler demain", fontSize = 11.sp) }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onMovement(product, "ENTRÉE") }, modifier = Modifier.weight(1f)) {
                            Text("+ Entrée", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { onMovement(product, "SORTIE") }, modifier = Modifier.weight(1f)) {
                            Text("− Sortie", fontSize = 12.sp)
                        }
                        TextButton(onClick = { onEdit(product) }) { Text("Modifier", fontSize = 12.sp) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun MovementList(movements: List<StockMovement>) {
    if (movements.isEmpty()) {
        EmptyState("Aucun mouvement", "Les entrées et sorties de stock apparaîtront ici.")
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        items(movements, key = { it.id }) { movement ->
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (movement.type == "ENTRÉE") LightGreen else LightOrange,
                        shape = CircleShape,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Text(
                            if (movement.type == "ENTRÉE") "+" else "−",
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(top = 7.dp),
                            fontSize = 19.sp,
                            color = if (movement.type == "ENTRÉE") Green else Orange
                        )
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(movement.productName, fontWeight = FontWeight.SemiBold)
                        Text("${movement.type.lowercase().replaceFirstChar { it.uppercase() }} • ${formatDate(movement.createdAt)}", fontSize = 11.sp, color = Muted)
                    }
                    Text("${if (movement.type == "ENTRÉE") "+" else "−"}${movement.quantity}", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun InvoicePanel(products: List<Product>, onCreate: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(20.dp)) {
                Text("Factures PDF", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Créez une facture hors ligne à partir de vos produits et enregistrez-la au format PDF sur votre appareil.",
                    color = Muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Spacer(Modifier.height(18.dp))
                Button(onClick = onCreate, enabled = products.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                    Text("Créer une facture")
                }
            }
        }
        if (products.isEmpty()) Text("Ajoutez d’abord un produit pour créer une facture.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun EmptyState(title: String, detail: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(detail, color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun ProductEditorDialog(
    initial: Product?,
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var reference by remember(initial) { mutableStateOf(initial?.reference.orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.category ?: "Peinture") }
    var quantity by remember(initial) { mutableStateOf(initial?.quantity?.toString() ?: "0") }
    var minimum by remember(initial) { mutableStateOf(initial?.minimumQuantity?.toString() ?: "2") }
    var price by remember(initial) { mutableStateOf(initial?.let { "%.2f".format(Locale.FRANCE, it.unitPriceCents / 100.0) } ?: "0,00") }
    var validation by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nouveau produit" else "Modifier le produit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nom du produit *") }, singleLine = true)
                OutlinedTextField(reference, { reference = it }, label = { Text("Référence") }, singleLine = true)
                OutlinedTextField(category, { category = it }, label = { Text("Catégorie") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(quantity, { quantity = it }, label = { Text("Stock") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), enabled = initial == null)
                    OutlinedTextField(minimum, { minimum = it }, label = { Text("Seuil bas") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(price, { price = it }, label = { Text("Prix unitaire (€)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                validation?.let { Text(it, color = Orange, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val stockValue = quantity.toIntOrNull()
                val minimumValue = minimum.toIntOrNull()
                val priceValue = price.trim().replace(',', '.').toDoubleOrNull()
                if (name.isBlank() || stockValue == null || minimumValue == null || priceValue == null ||
                    stockValue < 0 || minimumValue < 0 || priceValue < 0
                ) {
                    validation = "Vérifiez le nom, les quantités et le prix."
                } else {
                    onSave(
                        Product(
                            id = initial?.id ?: 0,
                            name = name.trim(),
                            reference = reference.trim(),
                            category = category.trim().ifBlank { "Divers" },
                            quantity = stockValue,
                            minimumQuantity = minimumValue,
                            unitPriceCents = (priceValue * 100).toLong(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }) { Text("Enregistrer") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = { confirmDelete = true }) { Text("Supprimer", color = Orange) }
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
        }
    )
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer ce produit ?") },
            text = { Text("Les mouvements associés seront également supprimés.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete?.invoke()
                }) { Text("Supprimer", color = Orange) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Garder") } }
        )
    }
}

@Composable
private fun MovementDialog(
    product: Product,
    type: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var quantity by remember { mutableStateOf("1") }
    var validation by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sortie de stock".takeIf { type == "SORTIE" } ?: "Entrée de stock") },
        text = {
            Column {
                Text("${product.name} • stock actuel : ${product.quantity}", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    quantity,
                    { quantity = it },
                    label = { Text("Quantité") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                validation?.let { Text(it, color = Orange, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = quantity.toIntOrNull()
                if (amount == null || amount <= 0 || (type == "SORTIE" && amount > product.quantity)) {
                    validation = if (type == "SORTIE") "Quantité invalide ou supérieure au stock." else "Saisissez une quantité positive."
                } else onConfirm(amount)
            }) { Text("Valider") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun InvoiceDialog(
    products: List<Product>,
    onDismiss: () -> Unit,
    onGenerate: (String, Product, Int) -> Unit
) {
    var client by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(products.firstOrNull()) }
    var quantity by remember { mutableStateOf("1") }
    var validation by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouvelle facture") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(client, { client = it }, label = { Text("Nom du client") }, singleLine = true)
                Text("Produit", fontSize = 12.sp, color = Muted)
                products.forEach { product ->
                    val active = selected?.id == product.id
                    Surface(
                        onClick = { selected = product },
                        shape = RoundedCornerShape(9.dp),
                        color = if (active) LightGreen else Paper
                    ) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(product.name, Modifier.weight(1f), fontSize = 13.sp)
                            Text(formatCurrency(product.unitPriceCents), fontSize = 12.sp, color = Muted)
                        }
                    }
                }
                OutlinedTextField(
                    quantity, { quantity = it },
                    label = { Text("Quantité") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                validation?.let { Text(it, color = Orange, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = quantity.toIntOrNull()
                if (selected == null || amount == null || amount <= 0) validation = "Choisissez un produit et une quantité valide."
                else onGenerate(client.trim(), selected!!, amount)
            }) { Text("Enregistrer en PDF") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

private fun formatCurrency(cents: Long): String =
    NumberFormat.getCurrencyInstance(Locale.FRANCE).format(cents / 100.0)

private fun formatDate(time: Long): String =
    SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale.FRANCE).format(Date(time))
