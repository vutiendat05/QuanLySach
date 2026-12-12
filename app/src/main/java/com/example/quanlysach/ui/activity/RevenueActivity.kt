package com.example.quanlysach.ui.activity

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.quanlysach.R
import com.example.quanlysach.data.model.Order
import com.example.quanlysach.ui.adapter.TopBookAdapter

import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.MarkerView
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.*
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import com.github.mikephil.charting.utils.MPPointF
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.database.*
import java.text.DecimalFormat
import java.util.*
import kotlin.collections.ArrayList

data class TopBook(val name: String, val sales: Double, val imageUrl: String)

data class DailyDetailData(
    val dateStr: String,
    val revenue: Double,
    val orderCount: Int
)

class CustomMarkerView(
    context: Context,
    layoutResource: Int,
    private val dailyDetailsList: List<DailyDetailData>
) : MarkerView(context, layoutResource) {

    private val tvMarkerDate: TextView = findViewById(R.id.tvMarkerDate)
    private val tvMarkerRevenue: TextView = findViewById(R.id.tvMarkerRevenue)
    private val tvMarkerOrders: TextView = findViewById(R.id.tvMarkerOrders)

    override fun refreshContent(e: Entry?, highlight: Highlight?) {
        if (e != null) {
            val index = e.x.toInt()
            if (index in dailyDetailsList.indices) {
                val detail = dailyDetailsList[index]
                tvMarkerDate.text = detail.dateStr
                tvMarkerRevenue.text = "Doanh thu: ${DecimalFormat("#,### đ").format(detail.revenue)}"
                tvMarkerOrders.text = "Ước tính: ~${detail.orderCount} đơn sách"
            }
        }
        super.refreshContent(e, highlight)
    }

    override fun getOffset(): MPPointF {
        return MPPointF(-(width / 2f), -height.toFloat() - 15f)
    }
}

class RevenueActivity : AppCompatActivity() {

    private lateinit var tvRevenueValue: TextView
    private lateinit var tvOrderCount: TextView
    private lateinit var tvBooksSold: TextView
    private lateinit var barChart: BarChart
    private var lineChartDaily: LineChart? = null
    private lateinit var btnBack: ImageView
    private lateinit var rvTopBooks: RecyclerView

    // Dynamic UI elements for Events
    private lateinit var btnYearSelect: TextView
    private lateinit var btnMonthSelect: TextView
    private lateinit var tvHighlightMonth: TextView
    private lateinit var tvDailyRevenueTitle: TextView
    private lateinit var tvDailyTotalSubtitle: TextView
    private lateinit var tvPeakDayValue: TextView
    private lateinit var tvAvgDailyValue: TextView

    private val database = FirebaseDatabase.getInstance("https://booknode-app-default-rtdb.asia-southeast1.firebasedatabase.app/")
        .getReference("Orders")

    private var selectedYear = Calendar.getInstance().get(Calendar.YEAR)
    private var selectedMonth = Calendar.getInstance().get(Calendar.MONTH) // 0-based index (0 = Jan, 10 = Nov)

    private val allOrdersList = mutableListOf<Order>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_revenue)

        initViews()
        setupEvents()
        setupBottomNav()
        loadRevenueDataFromFirebase()
    }

    private fun initViews() {
        tvRevenueValue = findViewById(R.id.tvRevenueValue)
        tvOrderCount = findViewById(R.id.tvOrderCount)
        tvBooksSold = findViewById(R.id.tvBooksSold)
        barChart = findViewById(R.id.barChart)
        lineChartDaily = findViewById(R.id.lineChartDaily)
        btnBack = findViewById(R.id.btnBack)
        rvTopBooks = findViewById(R.id.rvTopBooks)

        btnYearSelect = findViewById(R.id.btnYearSelect)
        btnMonthSelect = findViewById(R.id.btnMonthSelect)
        tvHighlightMonth = findViewById(R.id.tvHighlightMonth)
        tvDailyRevenueTitle = findViewById(R.id.tvDailyRevenueTitle)
        tvDailyTotalSubtitle = findViewById(R.id.tvDailyTotalSubtitle)
        tvPeakDayValue = findViewById(R.id.tvPeakDayValue)
        tvAvgDailyValue = findViewById(R.id.tvAvgDailyValue)

        rvTopBooks.layoutManager = LinearLayoutManager(this)

        btnYearSelect.text = "Năm $selectedYear ▾"
        btnMonthSelect.text = "Tháng ${selectedMonth + 1} ▾"
    }

    private fun setupEvents() {
        btnBack.setOnClickListener { finish() }

        btnYearSelect.setOnClickListener { view -> showYearMenu(view) }
        btnMonthSelect.setOnClickListener { view -> showMonthMenu(view) }
        tvHighlightMonth.setOnClickListener { view -> showMonthMenu(view) }

        // Sự kiện chạm vào cột trong biểu đồ tháng -> tự động chọn tháng đó
        barChart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
            override fun onValueSelected(e: Entry?, h: Highlight?) {
                if (e != null) {
                    val monthIdx = e.x.toInt()
                    if (monthIdx in 0..11) {
                        selectedMonth = monthIdx
                        btnMonthSelect.text = "Tháng ${selectedMonth + 1} ▾"
                        processAndDisplayData()
                    }
                }
            }
            override fun onNothingSelected() {}
        })
    }

    private fun showYearMenu(anchorView: View) {
        val popup = PopupMenu(this, anchorView)
        val currentYr = Calendar.getInstance().get(Calendar.YEAR)
        for (y in currentYr downTo currentYr - 4) {
            popup.menu.add("Năm $y")
        }
        popup.setOnMenuItemClickListener { menuItem ->
            val yearStr = menuItem.title.toString().replace("Năm ", "").trim()
            selectedYear = yearStr.toIntOrNull() ?: currentYr
            btnYearSelect.text = "Năm $selectedYear ▾"
            processAndDisplayData()
            true
        }
        popup.show()
    }

    private fun showMonthMenu(anchorView: View) {
        val popup = PopupMenu(this, anchorView)
        for (m in 1..12) {
            popup.menu.add("Tháng $m")
        }
        popup.setOnMenuItemClickListener { menuItem ->
            val monthStr = menuItem.title.toString().replace("Tháng ", "").trim()
            val monthInt = monthStr.toIntOrNull() ?: 1
            selectedMonth = monthInt - 1
            btnMonthSelect.text = "Tháng ${selectedMonth + 1} ▾"
            processAndDisplayData()
            true
        }
        popup.show()
    }

    private fun loadRevenueDataFromFirebase() {
        database.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                allOrdersList.clear()

                for (orderSnap in snapshot.children) {
                    val order = orderSnap.getValue(Order::class.java)
                    if (order != null) {
                        if (order.status == "thanh_cong" || order.status == "Thành công") {
                            allOrdersList.add(order)
                        }
                    } else {
                        for (subSnap in orderSnap.children) {
                            val subOrder = subSnap.getValue(Order::class.java)
                            if (subOrder != null && (subOrder.status == "thanh_cong" || subOrder.status == "Thành công")) {
                                allOrdersList.add(subOrder)
                            }
                        }
                    }
                }
                processAndDisplayData()
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun processAndDisplayData() {
        var totalYearRevenue = 0.0
        var totalYearOrders = 0
        var totalYearBooks = 0

        val monthlyRevenueMap = FloatArray(12) { 0f }
        val bookSalesMap = mutableMapOf<String, Pair<Double, String>>()

        val cal = Calendar.getInstance()

        for (order in allOrdersList) {
            val orderTime = if (order.createdAt > 0L) order.createdAt else System.currentTimeMillis()
            cal.timeInMillis = orderTime

            val orderYr = cal.get(Calendar.YEAR)
            val orderMth = cal.get(Calendar.MONTH) // 0..11

            if (orderYr == selectedYear) {
                totalYearRevenue += order.finalTotal
                totalYearOrders++

                order.orderItems.forEach { item ->
                    val sl = item.soLuong
                    val ten = item.tenSach ?: "Sách không tên"
                    val anh = item.hinhAnh ?: ""
                    totalYearBooks += sl

                    val curr = bookSalesMap[ten] ?: Pair(0.0, anh)
                    bookSalesMap[ten] = Pair(curr.first + sl.toDouble(), anh)
                }

                if (orderMth in 0..11) {
                    monthlyRevenueMap[orderMth] += order.finalTotal.toFloat()
                }
            }
        }

        tvRevenueValue.text = formatCurrency(totalYearRevenue)
        tvOrderCount.text = totalYearOrders.toString()
        tvBooksSold.text = totalYearBooks.toString()

        val top5Data: List<TopBook> = bookSalesMap.toList()
            .sortedByDescending { it.second.first }
            .take(5)
            .map { pair -> TopBook(name = pair.first, sales = pair.second.first, imageUrl = pair.second.second) }

        rvTopBooks.adapter = TopBookAdapter(top5Data)

        renderBarChart(monthlyRevenueMap)
        processMonthlyDailyDetail()
    }

    private fun processMonthlyDailyDetail() {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, selectedYear)
        cal.set(Calendar.MONTH, selectedMonth)
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val dailyRevenueArray = FloatArray(daysInMonth) { 0f }
        val dailyOrdersArray = IntArray(daysInMonth) { 0 }
        var monthTotalRev = 0.0
        var monthTotalOrders = 0

        for (order in allOrdersList) {
            val orderTime = if (order.createdAt > 0L) order.createdAt else System.currentTimeMillis()
            cal.timeInMillis = orderTime

            if (cal.get(Calendar.YEAR) == selectedYear && cal.get(Calendar.MONTH) == selectedMonth) {
                monthTotalRev += order.finalTotal
                monthTotalOrders++

                val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH) // 1..daysInMonth
                if (dayOfMonth in 1..daysInMonth) {
                    dailyRevenueArray[dayOfMonth - 1] += order.finalTotal.toFloat()
                    dailyOrdersArray[dayOfMonth - 1]++
                }
            }
        }

        var peakDay = 1
        var peakRevenue = 0f
        for (i in 0 until daysInMonth) {
            if (dailyRevenueArray[i] > peakRevenue) {
                peakRevenue = dailyRevenueArray[i]
                peakDay = i + 1
            }
        }

        val displayMonthNum = selectedMonth + 1
        tvHighlightMonth.text = "Tháng $displayMonthNum: ${formatShortCurrency(monthTotalRev)}"
        tvDailyRevenueTitle.text = "Doanh thu theo ngày - Tháng $displayMonthNum"
        tvDailyTotalSubtitle.text = "Tổng tháng: ${formatCurrency(monthTotalRev)} • $monthTotalOrders đơn"

        if (peakRevenue > 0) {
            tvPeakDayValue.text = "Ngày $peakDay/$displayMonthNum • ${formatShortCurrency(peakRevenue.toDouble())}"
        } else {
            tvPeakDayValue.text = "Chưa có dữ liệu"
        }

        val avgDaily = if (daysInMonth > 0) monthTotalRev / daysInMonth else 0.0
        tvAvgDailyValue.text = formatCurrency(avgDaily)

        // Tạo danh sách thông tin chi tiết từng ngày cho Popup Marker
        val dailyDetailsList = mutableListOf<DailyDetailData>()
        for (i in 0 until daysInMonth) {
            val dayNum = i + 1
            val dayStr = String.format(Locale.US, "Ngày %02d/%02d/%d", dayNum, displayMonthNum, selectedYear)
            dailyDetailsList.add(
                DailyDetailData(
                    dateStr = dayStr,
                    revenue = dailyRevenueArray[i].toDouble(),
                    orderCount = dailyOrdersArray[i]
                )
            )
        }

        renderDailyLineChart(dailyRevenueArray, dailyDetailsList)
    }

    private fun renderBarChart(monthlyData: FloatArray) {
        val entries = ArrayList<BarEntry>()
        val labels = arrayOf("T1", "T2", "T3", "T4", "T5", "T6", "T7", "T8", "T9", "T10", "T11", "T12")

        for (i in 0..11) {
            entries.add(BarEntry(i.toFloat(), monthlyData[i]))
        }

        val dataSet = BarDataSet(entries, "Doanh thu (VNĐ)").apply {
            color = Color.parseColor("#22C55E")
            valueTextColor = Color.parseColor("#1E293B")
            valueTextSize = 9f
            valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    return if (value >= 1000f) "${String.format(Locale.US, "%.1f", value / 1000f)}k" else value.toInt().toString()
                }
            }
        }

        barChart.xAxis.apply {
            valueFormatter = IndexAxisValueFormatter(labels)
            position = XAxis.XAxisPosition.BOTTOM
            granularity = 1f
            isGranularityEnabled = true
            setDrawGridLines(false)
        }

        barChart.apply {
            this.data = BarData(dataSet)
            description.isEnabled = false
            axisRight.isEnabled = false
            axisLeft.axisMinimum = 0f
            setFitBars(true)
            animateY(800)
            invalidate()
        }
    }

    private fun renderDailyLineChart(dailyData: FloatArray, dailyDetailsList: List<DailyDetailData>) {
        val lineChart = lineChartDaily ?: return
        val entries = ArrayList<Entry>()
        val dayLabels = ArrayList<String>()

        for (i in dailyData.indices) {
            entries.add(Entry(i.toFloat(), dailyData[i]))
            dayLabels.add("N${i + 1}")
        }

        val dataSet = LineDataSet(entries, "Doanh thu ngày").apply {
            color = Color.parseColor("#0F766E")
            setCircleColor(Color.parseColor("#0F766E"))
            lineWidth = 2.5f
            circleRadius = 3.5f
            setDrawCircleHole(true)
            circleHoleColor = Color.parseColor("#0F766E")
            circleHoleRadius = 1.5f
            setDrawValues(false) // Ẩn chữ giá trị trực tiếp để Tooltip hiển thị đẹp hơn
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawFilled(true)
            fillColor = Color.parseColor("#CCFBF1")
            fillAlpha = 150
            highLightColor = Color.parseColor("#0F766E")
            setDrawHighlightIndicators(true)
            highlightLineWidth = 1f
        }

        lineChart.xAxis.apply {
            valueFormatter = IndexAxisValueFormatter(dayLabels)
            position = XAxis.XAxisPosition.BOTTOM
            granularity = 5f
            isGranularityEnabled = true
            setDrawGridLines(false)
        }

        // Tạo Custom MarkerView hiển thị thông tin khi người dùng chạm vào nút tròn trên biểu đồ
        val marker = CustomMarkerView(this, R.layout.custom_marker_view, dailyDetailsList)
        marker.chartView = lineChart

        lineChart.apply {
            this.data = LineData(dataSet)
            this.marker = marker
            description.isEnabled = false
            axisRight.isEnabled = false
            axisLeft.axisMinimum = 0f
            setTouchEnabled(true)
            isHighlightPerTapEnabled = true
            animateX(800)
            invalidate()
        }
    }

    private fun formatCurrency(amount: Double): String {
        return DecimalFormat("#,### đ").format(amount)
    }

    private fun formatShortCurrency(amount: Double): String {
        return if (amount >= 1_000_000_000) {
            "${String.format(Locale.US, "%.1f", amount / 1_000_000_000)} Tỷ"
        } else if (amount >= 1_000_000) {
            "${String.format(Locale.US, "%.1f", amount / 1_000_000)} Tr"
        } else if (amount >= 1_000) {
            "${(amount / 1_000).toInt()}k"
        } else {
            "${amount.toInt()} đ"
        }
    }

    private fun setupBottomNav() {
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigationAdmin)
        bottomNav.selectedItemId = R.id.nav_admin_reports
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_admin_home -> { startActivity(Intent(this, AdminActivity::class.java)); finish(); true }
                R.id.nav_admin_books -> { startActivity(Intent(this, ManageBooksActivity::class.java)); finish(); true }
                getItemId(bottomNav, R.id.nav_admin_users) -> { startActivity(Intent(this, ManageUsersActivity::class.java)); finish(); true }
                getItemId(bottomNav, R.id.nav_admin_orders) -> { startActivity(Intent(this, ManageOrdersActivity::class.java)); finish(); true }
                R.id.nav_admin_reports -> true
                else -> false
            }
        }
    }

    private fun getItemId(bottomNav: BottomNavigationView, defaultId: Int): Int {
        val menu = bottomNav.menu
        for (i in 0 until menu.size()) {
            val item = menu.getItem(i)
            if (item.itemId == defaultId) return defaultId
        }
        return defaultId
    }
}