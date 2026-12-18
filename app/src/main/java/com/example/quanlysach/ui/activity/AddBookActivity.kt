package com.example.quanlysach.ui.activity

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.cloudinary.android.MediaManager
import com.cloudinary.android.callback.ErrorInfo
import com.cloudinary.android.callback.UploadCallback
import androidx.appcompat.app.AlertDialog
import com.example.quanlysach.R
import com.example.quanlysach.data.model.Book
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.*
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

class AddBookActivity : AppCompatActivity() {

    private lateinit var imgBookPreview: ImageView
    private var uploadedImageUrl: String = ""
    private var uploadedVideoUrl: String = ""
    private val dbUrl = "https://booknode-app-default-rtdb.asia-southeast1.firebasedatabase.app/"

    private val IMBB_API_KEY = "ed361b16e0c52c67d1122f4d031bbe85"

    // 🌟 BỘ CHỌN ẢNH TỪ ĐIỆN THOẠI
    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            Glide.with(this).load(uri).into(imgBookPreview)
            uploadImageToImgBB(uri)
        }
    }

    private var videoUri: Uri? = null

    // 🌟 BỘ CHỌN VIDEO TỪ ĐIỆN THOẠI
    private val selectVideoLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            videoUri = uri

            val layoutVideoPreview = findViewById<FrameLayout>(R.id.layoutVideoPreview)
            val tvSelectedVideo = findViewById<TextView>(R.id.tvSelectedVideo)
            val videoPreview = findViewById<VideoView>(R.id.videoPreview)

            layoutVideoPreview.visibility = View.VISIBLE
            tvSelectedVideo.text = "Đã chọn 1 video"

            videoPreview.setVideoURI(uri)
            videoPreview.seekTo(1) // Xem trước frame đầu tiên của video
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_book)

        val edtTen = findViewById<EditText>(R.id.edtTenSach)
        val edtTacGia = findViewById<EditText>(R.id.edtTacGia)
        val edtGia = findViewById<EditText>(R.id.edtGia)
        val edtSoLuong = findViewById<EditText>(R.id.edtSoLuong)
        val spinnerTheLoai = findViewById<Spinner>(R.id.spinnerTheLoai)
        val edtTags = findViewById<EditText>(R.id.edtTags)
        val edtMoTa = findViewById<EditText>(R.id.edtMoTa)

        val btnSelectImage = findViewById<Button>(R.id.btnSelectImage)
        imgBookPreview = findViewById(R.id.imgBookPreview)

        val btnAdd = findViewById<Button>(R.id.btnAddBook)
        val btnBack = findViewById<ImageView>(R.id.btnBack)

        btnBack.setOnClickListener { finish() }

        btnSelectImage.setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        // Cấu hình danh sách Thể loại cho Spinner
        val categories = listOf("Thể loại", "Cuộc sống", "Ngôn tình", "Kinh tế", "Thiếu nhi", "Văn học", "Kỹ năng")
        val adapterSpinner = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, categories)
        spinnerTheLoai.adapter = adapterSpinner
        spinnerTheLoai.setSelection(0)

        // Bắt sự kiện chọn video từ máy
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnSelectVideo).setOnClickListener {
            selectVideoLauncher.launch("video/*")
        }

        // Phát/Tạm dừng video preview khi bấm nút Play chính giữa
        val videoPreview = findViewById<VideoView>(R.id.videoPreview)
        findViewById<ImageView>(R.id.btnPlayPreview).setOnClickListener {
            if (videoPreview.isPlaying) {
                videoPreview.pause()
            } else {
                videoPreview.start()
            }
        }

        // KHI BẤM NÚT "LƯU SÁCH MỚI"
        btnAdd.setOnClickListener {
            val ten = edtTen.text.toString().trim()
            val tacGia = edtTacGia.text.toString().trim()
            val giaStr = edtGia.text.toString().trim()
            val soLuongStr = edtSoLuong.text.toString().trim()
            val theLoai = spinnerTheLoai.selectedItem.toString()

            val tagsInput = edtTags.text.toString().trim()
            val tags = if (tagsInput.isNotEmpty()) tagsInput.split(",").map { it.trim() } else emptyList()
            val moTa = edtMoTa.text.toString().trim()

            // Kiểm tra thông tin bắt buộc
            if (ten.isEmpty() || giaStr.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập đủ thông tin!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (uploadedImageUrl.isEmpty()) {
                Toast.makeText(this, "Vui lòng chọn ảnh bìa và chờ tải lên!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (theLoai == "Thể loại") {
                Toast.makeText(this, "Vui lòng chọn thể loại!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val gia = giaStr.toIntOrNull() ?: 0
            val soLuong = soLuongStr.toIntOrNull() ?: 0

            // 🔍 BƯỚC KIỂM TRA SÁCH TRÙNG TRONG KHO (PHƯƠNG ÁN 2)
            checkDuplicateBookAndSave(ten, tacGia, gia, soLuong, moTa, theLoai, tags)
        }
    }

    private fun checkDuplicateBookAndSave(
        ten: String, tacGia: String, gia: Int, soLuong: Int,
        moTa: String, theLoai: String, tags: List<String>
    ) {
        val dbRef = FirebaseDatabase.getInstance(dbUrl).getReference("Books")

        dbRef.get().addOnSuccessListener { snapshot ->
            var existingBook: Book? = null

            for (bookSnap in snapshot.children) {
                val book = bookSnap.getValue(Book::class.java)
                if (book != null && book.tenSach.trim().equals(ten, ignoreCase = true)) {
                    if (tacGia.isEmpty() || book.tacGia.trim().equals(tacGia, ignoreCase = true)) {
                        existingBook = book
                        break
                    }
                }
            }

            if (existingBook != null) {
                // HỆ THỐNG PHÁT HIỆN SÁCH TRÙNG - HIỂN THỊ CẢNH BÁO (PHƯƠNG ÁN 2)
                val currentQty = existingBook.soLuong
                val newTotalQty = currentQty + soLuong

                AlertDialog.Builder(this)
                    .setTitle("⚠️ Sách đã có trong kho!")
                    .setMessage("Sách '${existingBook.tenSach}'${if (existingBook.tacGia.isNotEmpty()) " của tác giả '${existingBook.tacGia}'" else ""} đã tồn tại trong kho.\n\n• Số lượng hiện tại: $currentQty cuốn\n• Số lượng vừa nhập: $soLuong cuốn\n\nBạn muốn cập nhật cộng dồn hay tạo một sản phẩm sách mới?")
                    .setPositiveButton("Cập nhật ($newTotalQty cuốn)") { _, _ ->
                        dbRef.child(existingBook.id).child("soLuong").setValue(newTotalQty)
                            .addOnSuccessListener {
                                Toast.makeText(this, "🎉 Đã cộng dồn thành công! Tổng số lượng hiện tại: $newTotalQty cuốn", Toast.LENGTH_LONG).show()
                                finish()
                            }
                            .addOnFailureListener { e ->
                                Toast.makeText(this, "❌ Lỗi: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                    }
                    .setNegativeButton("Tạo sách mới") { _, _ ->
                        proceedCreateBook(ten, tacGia, gia, soLuong, moTa, theLoai, tags)
                    }
                    .setNeutralButton("Hủy", null)
                    .show()
            } else {
                proceedCreateBook(ten, tacGia, gia, soLuong, moTa, theLoai, tags)
            }
        }.addOnFailureListener {
            proceedCreateBook(ten, tacGia, gia, soLuong, moTa, theLoai, tags)
        }
    }

    private fun proceedCreateBook(
        ten: String, tacGia: String, gia: Int, soLuong: Int,
        moTa: String, theLoai: String, tags: List<String>
    ) {
        val id = "BOOK_" + System.currentTimeMillis()
        if (videoUri != null) {
            uploadVideoAndSaveBook(id, ten, tacGia, gia, soLuong, moTa, theLoai, tags)
        } else {
            saveBookToFirebase(id, ten, tacGia, gia, soLuong, moTa, theLoai, tags, "")
        }
    }

    // 🌟 HÀM TẢI VIDEO LÊN CLOUDINARY VÀ LƯU SÁCH
    private fun uploadVideoAndSaveBook(
        id: String, ten: String, tacGia: String, gia: Int, soLuong: Int,
        moTa: String, theLoai: String, tags: List<String>
    ) {
        val progressVideoUpload = findViewById<ProgressBar>(R.id.progressVideoUpload)
        val tvVideoProgress = findViewById<TextView>(R.id.tvVideoProgress)

        progressVideoUpload.visibility = View.VISIBLE
        tvVideoProgress.visibility = View.VISIBLE

        val uri = videoUri ?: return

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // 1. Copy video sang cache file vật lý
                val file = File(cacheDir, "temp_video_${System.currentTimeMillis()}.mp4")
                contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                // 2. Upload video bằng Cloudinary
                MediaManager.get().upload(file.absolutePath)
                    .option("resource_type", "video")
                    .callback(object : UploadCallback {
                        override fun onStart(requestId: String?) {}
                        override fun onProgress(requestId: String?, bytes: Long, totalBytes: Long) {
                            val progress = if (totalBytes > 0) (bytes * 100 / totalBytes).toInt() else 0
                            runOnUiThread {
                                progressVideoUpload.progress = progress
                                tvVideoProgress.text = String.format("%d%%", progress)
                            }
                        }
                        override fun onSuccess(requestId: String?, resultData: MutableMap<Any?, Any?>?) {
                            val videoUrl = resultData?.get("secure_url")?.toString() ?: ""
                            runOnUiThread {
                                progressVideoUpload.visibility = View.GONE
                                tvVideoProgress.visibility = View.GONE
                                saveBookToFirebase(id, ten, tacGia, gia, soLuong, moTa, theLoai, tags, videoUrl)
                            }
                        }
                        override fun onError(requestId: String?, error: ErrorInfo?) {
                            runOnUiThread {
                                progressVideoUpload.visibility = View.GONE
                                tvVideoProgress.visibility = View.GONE
                                Toast.makeText(this@AddBookActivity, "❌ Lỗi tải video: ${error?.description}", Toast.LENGTH_LONG).show()
                            }
                        }
                        override fun onReschedule(requestId: String?, error: ErrorInfo?) {}
                    }).dispatch()
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    progressVideoUpload.visibility = View.GONE
                    tvVideoProgress.visibility = View.GONE
                    Toast.makeText(this@AddBookActivity, "❌ Lỗi tải video: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 🌟 HÀM GHI DỮ LIỆU SÁCH LÊN FIREBASE REALTIME DATABASE
    private fun saveBookToFirebase(
        id: String, ten: String, tacGia: String, gia: Int, soLuong: Int,
        moTa: String, theLoai: String, tags: List<String>, videoUrl: String
    ) {
        val db = FirebaseDatabase.getInstance("https://booknode-app-default-rtdb.asia-southeast1.firebasedatabase.app/").getReference("Books")

        val book = Book(
            id = id,
            tenSach = ten,
            tacGia = tacGia,
            gia = gia,
            moTa = moTa,
            hinhAnh = uploadedImageUrl, // Đường dẫn ảnh từ ImgBB
            soLuong = soLuong,
            theLoai = theLoai,
            tags = tags,
            timestamp = System.currentTimeMillis(),
            videoUrl = videoUrl // Đường dẫn video từ Firebase Storage
        )

        db.child(id).setValue(book)
            .addOnSuccessListener {
                Toast.makeText(this, "🎉 Thêm sách thành công!", Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "❌ Lỗi: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    // =========================================================
    // HÀM XỬ LÝ ẢNH VÀ TẢI LÊN IMGBB
    // =========================================================
    private fun uploadImageToImgBB(uri: Uri) {
        Toast.makeText(this, "Đang tải ảnh bìa lên...", Toast.LENGTH_SHORT).show()
        val base64Image = encodeImageToBase64(uri)
        val client = OkHttpClient()

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("key", IMBB_API_KEY)
            .addFormDataPart("image", base64Image)
            .build()

        val request = Request.Builder()
            .url("https://api.imgbb.com/1/upload")
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread { Toast.makeText(this@AddBookActivity, "Lỗi mạng khi tải ảnh!", Toast.LENGTH_SHORT).show() }
            }

            override fun onResponse(call: Call, response: Response) {
                if (response.isSuccessful) {
                    val responseData = response.body?.string()
                    val jsonObject = JSONObject(responseData!!)
                    uploadedImageUrl = jsonObject.getJSONObject("data").getString("url")

                    runOnUiThread {
                        Toast.makeText(this@AddBookActivity, "Tải ảnh hoàn tất! Có thể thêm sách.", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    runOnUiThread { Toast.makeText(this@AddBookActivity, "Lỗi API ImgBB", Toast.LENGTH_SHORT).show() }
                }
            }
        })
    }

    private fun encodeImageToBase64(uri: Uri): String {
        val inputStream = contentResolver.openInputStream(uri)
        val bitmap = BitmapFactory.decodeStream(inputStream)
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, baos)
        val b = baos.toByteArray()
        return Base64.encodeToString(b, Base64.DEFAULT)
    }
}