package com.pythrow.arm.ui.adapters

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.pythrow.arm.databinding.ItemExampleCardBinding

class ExampleAdapter(
    initialExamples: List<Example>,
    private val onExampleClick: (Example) -> Unit
) : RecyclerView.Adapter<ExampleAdapter.ExampleViewHolder>() {

    private val examples = initialExamples.toMutableList()

    inner class ExampleViewHolder(private val binding: ItemExampleCardBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(example: Example) {
            binding.exampleTitle.text = example.title
            binding.exampleDescription.text = example.description

            binding.categoryBadge.text = example.category
            binding.categoryBadge.chipBackgroundColor =
                ColorStateList.valueOf(getCategoryColor(example.category))
            binding.categoryBadge.chipStrokeWidth = 0f

            binding.levelBadge.text = example.level
            binding.levelBadge.chipBackgroundColor =
                ColorStateList.valueOf(getLevelColor(example.level))
            binding.levelBadge.chipStrokeWidth = 0f

            binding.exampleTags.text = "Tags: ${example.tags.take(3).joinToString(", ")}"

            val codePreview = example.code.lineSequence().take(2).joinToString("\n")
            binding.codePreview.text = if (codePreview.length > 100) {
                codePreview.take(100) + "..."
            } else {
                codePreview
            }

            binding.root.setOnClickListener { onExampleClick(example) }
            binding.btnLoad.setOnClickListener { onExampleClick(example) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ExampleViewHolder {
        val binding = ItemExampleCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ExampleViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ExampleViewHolder, position: Int) {
        holder.bind(examples[position])
    }

    override fun getItemCount(): Int = examples.size

    fun updateExamples(newExamples: List<Example>) {
        val oldExamples = examples.toList()
        val diffResult = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldExamples.size

            override fun getNewListSize(): Int = newExamples.size

            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                return oldExamples[oldItemPosition].id == newExamples[newItemPosition].id
            }

            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                return oldExamples[oldItemPosition] == newExamples[newItemPosition]
            }
        })

        examples.clear()
        examples.addAll(newExamples)
        diffResult.dispatchUpdatesTo(this)
    }

    private fun getCategoryColor(category: String): Int {
        return when (category) {
            "Basics" -> 0xFF346AA0.toInt()
            "Control Flow" -> 0xFF2F7D62.toInt()
            "Loops" -> 0xFF6B5BB4.toInt()
            "Data Structures" -> 0xFF9B6A30.toInt()
            "Functions" -> 0xFFA34D52.toInt()
            "Error Handling" -> 0xFF9B4E7A.toInt()
            "Algorithms" -> 0xFF2D7D89.toInt()
            "OOP" -> 0xFF4269A6.toInt()
            "Strings" -> 0xFF9A5A39.toInt()
            "Advanced" -> 0xFF7250B3.toInt()
            "Files" -> 0xFF2A7E96.toInt()
            "Functional" -> 0xFF4F8A4A.toInt()
            else -> 0xFF55606D.toInt()
        }
    }

    private fun getLevelColor(level: String): Int {
        return when (level) {
            "Beginner" -> 0xFF2F7D62.toInt()
            "Intermediate" -> 0xFF9B6A30.toInt()
            "Advanced" -> 0xFFA34D52.toInt()
            else -> 0xFF55606D.toInt()
        }
    }
}
