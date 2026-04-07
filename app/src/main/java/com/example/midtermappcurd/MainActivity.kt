package com.example.midtermappcurd

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import java.io.ByteArrayOutputStream
import java.io.InputStream

// Model dữ liệu chuẩn theo yêu cầu
data class UserItem(
    val id: String = "",
    val username: String = "",
    val password: String = "",
    val role: String = "user",
    val file: String = "" // Trường file lưu chuỗi ảnh Base64
)

// --- HÀM HỖ TRỢ XỬ LÝ ẢNH BASE64 ---
fun encodeImageToBase64(bitmap: Bitmap): String {
    val outputStream = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 40, outputStream) // Nén ảnh 40% cho nhẹ
    val byteArray = outputStream.toByteArray()
    return Base64.encodeToString(byteArray, Base64.DEFAULT)
}

fun decodeBase64ToBitmap(base64Str: String): Bitmap? {
    return try {
        val decodedBytes = Base64.decode(base64Str, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
    } catch (e: Exception) {
        null
    }
}
// ------------------------------------

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseApp.initializeApp(this)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    var currentScreen by remember { mutableStateOf("login") }
    var loggedInUserId by remember { mutableStateOf("") } // Lưu ID người dùng

    when (currentScreen) {
        "login" -> LoginScreen(
            onLoginSuccess = { role, userId ->
                loggedInUserId = userId // Lưu lại ID
                if (role == "admin") currentScreen = "admin_dashboard"
                else currentScreen = "user_dashboard"
            },
            onNavigateToRegister = { currentScreen = "register" }
        )
        "register" -> RegisterScreen(
            onRegisterSuccess = { currentScreen = "login" },
            onBack = { currentScreen = "login" }
        )
        "admin_dashboard" -> AdminDashboardScreen(
            adminId = loggedInUserId,
            onLogout = { currentScreen = "login" })
        "user_dashboard" -> UserDashboardScreen(
            userId = loggedInUserId, // Truyền ID sang đây
            onLogout = { currentScreen = "login" }
        )
    }
}

// ================= ADMIN DASHBOARD (CRUD) =================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(adminId: String, onLogout: () -> Unit) {
    var userList by remember { mutableStateOf(listOf<UserItem>()) }
    var currentAdmin by remember { mutableStateOf<UserItem?>(null) } // Lưu thông tin Admin đang đăng nhập
    var isLoading by remember { mutableStateOf(true) }
    var showDialog by remember { mutableStateOf(false) }
    var selectedUser by remember { mutableStateOf<UserItem?>(null) }

    val db = FirebaseFirestore.getInstance()

    // Hàm lấy danh sách tất cả User (để quản lý)
    fun fetchUsers() {
        db.collection("user").get().addOnSuccessListener { result ->
            userList = result.map { doc ->
                UserItem(
                    id = doc.id,
                    username = doc.getString("username") ?: "",
                    password = doc.getString("password") ?: "",
                    role = doc.getString("role") ?: "user",
                    file = doc.getString("file") ?: ""
                )
            }
            isLoading = false
        }
    }

    // Hàm lấy thông tin cá nhân của Admin
    fun fetchAdminData() {
        if (adminId.isNotEmpty()) {
            db.collection("user").document(adminId).get().addOnSuccessListener { doc ->
                if (doc.exists()) {
                    currentAdmin = UserItem(
                        id = doc.id,
                        username = doc.getString("username") ?: "",
                        role = doc.getString("role") ?: "admin",
                        file = doc.getString("file") ?: ""
                    )
                }
            }
        }
    }

    LaunchedEffect(adminId) {
        fetchAdminData()
        fetchUsers()
    }

    if (showDialog) {
        UserFormDialog(
            user = selectedUser,
            onDismiss = { showDialog = false },
            onSaveSuccess = {
                fetchUsers()
                fetchAdminData() // Cập nhật lại nếu admin tự sửa chính mình
                showDialog = false
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("QUẢN TRỊ VIÊN", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF8EC5FC),
                    titleContentColor = Color.White
                ),
                actions = {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.Default.ExitToApp, null, tint = Color.White)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { selectedUser = null; showDialog = true },
                containerColor = Color(0xFF8EC5FC), contentColor = Color.White
            ) { Text("+", fontSize = 24.sp) }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFFF5F7FA))
        ) {
            // --- PHẦN 1: HEADER HIỂN THỊ THÔNG TIN ADMIN ---
            Box(
                modifier = Modifier.fillMaxWidth().height(140.dp)
            ) {
                // Nền xanh phía sau avatar
                Box(modifier = Modifier.fillMaxWidth().height(70.dp).background(Color(0xFF8EC5FC)))

                // Avatar Admin
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).size(100.dp),
                    shape = CircleShape, color = Color.White, shadowElevation = 4.dp
                ) {
                    Box(modifier = Modifier.padding(4.dp).clip(CircleShape).background(Color(0xFFE3F2FD)), contentAlignment = Alignment.Center) {
                        val adminBitmap = remember(currentAdmin?.file) {
                            if (currentAdmin?.file?.isNotEmpty() == true) decodeBase64ToBitmap(currentAdmin!!.file) else null
                        }
                        if (adminBitmap != null) {
                            Image(bitmap = adminBitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Text(currentAdmin?.username?.take(1)?.uppercase() ?: "A", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color(0xFF8EC5FC))
                        }
                    }
                }
            }

            // Tên Admin
            Text(
                text = "Chào, ${currentAdmin?.username ?: "Admin"}",
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF333333)
            )
            Text(
                text = "Quyền: ADMINISTRATOR",
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontSize = 12.sp, color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(16.dp))
            Divider(modifier = Modifier.padding(horizontal = 16.dp), color = Color.LightGray)

            // --- PHẦN 2: DANH SÁCH QUẢN LÝ ---
            Text(
                "Danh sách người dùng (${userList.size})",
                modifier = Modifier.padding(16.dp, 8.dp),
                fontWeight = FontWeight.Bold, color = Color.Gray, fontSize = 14.sp
            )

            Box(modifier = Modifier.weight(1f)) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = Color(0xFF8EC5FC))
                } else if (userList.isEmpty()) {
                    Text("Không có dữ liệu", modifier = Modifier.align(Alignment.Center), color = Color.Gray)
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(userList) { user ->
                            UserCard(
                                user = user,
                                onEdit = { selectedUser = user; showDialog = true },
                                onDelete = {
                                    db.collection("user").document(user.id).delete().addOnSuccessListener { fetchUsers() }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
// ================= GIAO DIỆN CARD =================
@Composable
fun UserCard(user: UserItem, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {

            val bitmap = remember(user.file) { if (user.file.isNotEmpty()) decodeBase64ToBitmap(user.file) else null }

            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Avatar",
                    modifier = Modifier.size(50.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                val firstLetter = if (user.username.isNotEmpty()) user.username.take(1).uppercase() else "?"
                Box(
                    modifier = Modifier.size(50.dp).clip(CircleShape).background(Color(0xFF64B5F6)),
                    contentAlignment = Alignment.Center
                ) { Text(text = firstLetter, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(text = user.username, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color(0xFF333333))
                Spacer(modifier = Modifier.height(4.dp))
                Surface(shape = RoundedCornerShape(8.dp), color = if (user.role == "admin") Color(0xFFFFE0B2) else Color(0xFFE3F2FD)) {
                    Text(
                        text = "Role: ${user.role.uppercase()} | Pass: ${user.password}",
                        color = if (user.role == "admin") Color(0xFFE65100) else Color(0xFF1565C0),
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Row {
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Sửa", tint = Color(0xFF4CAF50)) }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Xóa", tint = Color(0xFFF44336)) }
            }
        }
    }
}

// ================= DIALOG THÊM / SỬA =================
@Composable
fun UserFormDialog(user: UserItem?, onDismiss: () -> Unit, onSaveSuccess: () -> Unit) {
    val context = LocalContext.current
    var username by remember { mutableStateOf(user?.username ?: "") }
    var password by remember { mutableStateOf(user?.password ?: "") }
    var role by remember { mutableStateOf(user?.role ?: "user") }
    var base64Image by remember { mutableStateOf(user?.file ?: "") }
    var isSaving by remember { mutableStateOf(false) }

    val db = FirebaseFirestore.getInstance()

    val launcher = rememberLauncherForActivityResult(contract = ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
                val rawBitmap = BitmapFactory.decodeStream(inputStream)
                val scaledBitmap = Bitmap.createScaledBitmap(rawBitmap, 250, 250, true) // Resize cho nhẹ DB
                base64Image = encodeImageToBase64(scaledBitmap)
            } catch (e: Exception) {
                Toast.makeText(context, "Lỗi chọn ảnh", Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(if (user == null) "Thêm người dùng" else "Cập nhật người dùng", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {

                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE0E0E0))
                        .clickable { launcher.launch("image/*") },
                    contentAlignment = Alignment.Center
                ) {
                    val bitmapToDisplay = decodeBase64ToBitmap(base64Image)
                    if (bitmapToDisplay != null) {
                        Image(bitmap = bitmapToDisplay.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Icon(Icons.Default.AddAPhoto, contentDescription = "Thêm ảnh", tint = Color.Gray, modifier = Modifier.size(32.dp))
                    }
                }
                Text("Nhấn để chọn ảnh", fontSize = 12.sp, color = Color.Gray)
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true)
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true)
                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role (admin/user)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (username.isBlank() || password.isBlank()) {
                        Toast.makeText(context, "Nhập đủ thông tin", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    isSaving = true
                    val data = mapOf("username" to username, "password" to password, "role" to role, "file" to base64Image)
                    if (user == null) {
                        db.collection("user").add(data).addOnSuccessListener { onSaveSuccess() }
                    } else {
                        db.collection("user").document(user.id).set(data).addOnSuccessListener { onSaveSuccess() }
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8EC5FC))
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Hủy", color = Color.Gray) } }
    )
}

// ================= USER DASHBOARD =================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserDashboardScreen(userId: String, onLogout: () -> Unit) {
    var currentUser by remember { mutableStateOf<UserItem?>(null) }
    val db = FirebaseFirestore.getInstance()

    // Hàm lấy dữ liệu User từ Firebase
    fun fetchUserData() {
        if (userId.isNotEmpty()) {
            db.collection("user").document(userId).get().addOnSuccessListener { doc ->
                if (doc.exists()) {
                    currentUser = UserItem(
                        id = doc.id,
                        username = doc.getString("username") ?: "",
                        password = doc.getString("password") ?: "",
                        role = doc.getString("role") ?: "user",
                        file = doc.getString("file") ?: ""
                    )
                }
            }
        }
    }

    // Tự động chạy khi mở màn hình
    LaunchedEffect(userId) {
        fetchUserData()
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("HỒ SƠ CỦA TÔI", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp) },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color(0xFF64B5F6),
                    titleContentColor = Color.White
                ),
                actions = {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.Default.ExitToApp, contentDescription = "Đăng xuất", tint = Color.White)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFFF5F7FA))
        ) {
            // --- PHẦN HEADER VỚI AVATAR ---
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(100.dp).background(Color(0xFF64B5F6))
                )

                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).size(120.dp),
                    shape = CircleShape, color = Color.White, shadowElevation = 8.dp
                ) {
                    Box(
                        modifier = Modifier.padding(4.dp).clip(CircleShape).background(Color(0xFFE3F2FD)),
                        contentAlignment = Alignment.Center
                    ) {
                        val bitmap = remember(currentUser?.file) {
                            if (currentUser?.file?.isNotEmpty() == true) decodeBase64ToBitmap(currentUser!!.file) else null
                        }

                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Avatar",
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            // Icon mặc định nếu chưa có ảnh
                            Icon(Icons.Default.ExitToApp, null, modifier = Modifier.size(40.dp), tint = Color(0xFF64B5F6))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // --- THÔNG TIN USER ---
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = currentUser?.username ?: "Đang tải...",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF333333)
                )
                Text(
                    text = "Quyền: ${currentUser?.role?.uppercase() ?: ""}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.Gray
                )
            }

            // Dùng Spacer với weight(1f) để đẩy nút Đăng xuất xuống sát đáy màn hình
            Spacer(modifier = Modifier.weight(1f))

            // --- NÚT ĐĂNG XUẤT ---
            Button(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth().padding(24.dp).height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF44336)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("ĐĂNG XUẤT", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}
// Thêm tham số onClick vào ProfileMenuItem
@Composable
fun ProfileMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }, // Gọi sự kiện khi bấm
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = Color(0xFF64B5F6), modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = title, fontWeight = FontWeight.Medium, color = Color(0xFF333333), modifier = Modifier.weight(1f))
            Icon(Icons.Default.Edit, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun ProfileMenuItem(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { },
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = Color(0xFF64B5F6), modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = title, fontWeight = FontWeight.Medium, color = Color(0xFF333333), modifier = Modifier.weight(1f))
            Icon(Icons.Default.Edit, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(16.dp))
        }
    }
}
