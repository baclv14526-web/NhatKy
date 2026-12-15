package com.nhatky.app.data

/** Cách sắp xếp timeline. [code] được truyền vào câu truy vấn SQL. */
enum class SortMode(val code: Int, val label: String) {
    NEWEST(0, "Mới nhất"),
    OLDEST(1, "Cũ nhất"),
    RANDOM(2, "Ngẫu nhiên")
}
