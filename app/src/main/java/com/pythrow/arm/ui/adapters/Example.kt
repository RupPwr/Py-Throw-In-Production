package com.pythrow.arm.ui.adapters

data class Example(
    val id: Int,
    val title: String,
    val description: String,
    val code: String,
    val category: String,
    val level: String,
    val tags: List<String>
)