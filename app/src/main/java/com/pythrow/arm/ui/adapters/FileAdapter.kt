package com.pythrow.arm.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ListPopupWindow
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.pythrow.arm.R
import com.pythrow.arm.databinding.ItemFileListBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FileAdapter(
    initialFiles: List<DocumentFile>,
    private val onFileAction: (DocumentFile, String) -> Unit,
    private val onSelectionChanged: ((Set<DocumentFile>) -> Unit)? = null
) : RecyclerView.Adapter<FileAdapter.FileViewHolder>() {

    private val files = initialFiles.toMutableList()
    private val selectedFiles: MutableSet<DocumentFile> = linkedSetOf()
    private var isSelectionMode = false

    inner class FileViewHolder(private val binding: ItemFileListBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(docFile: DocumentFile) {
            binding.fileName.text = docFile.name ?: "Unknown"
            binding.fileInfo.text = "${formatFileSize(docFile.length())} - ${formatLastModified(docFile.lastModified())}"
            renderSelectionState(docFile)

            binding.btnOpen.setOnClickListener {
                if (isSelectionMode) {
                    toggleSelection(docFile)
                } else {
                    onFileAction(docFile, "open")
                }
            }

            itemView.setOnLongClickListener {
                if (!isSelectionMode) {
                    isSelectionMode = true
                }
                toggleSelection(docFile)
                true
            }

            itemView.setOnClickListener {
                if (isSelectionMode) {
                    toggleSelection(docFile)
                } else {
                    onFileAction(docFile, "open")
                }
            }

            binding.btnMore.setOnClickListener { anchor ->
                if (isSelectionMode) {
                    toggleSelection(docFile)
                } else {
                    showFileOptionsMenu(docFile, anchor)
                }
            }
        }

        private fun renderSelectionState(docFile: DocumentFile) {
            val card: MaterialCardView = binding.root
            if (selectedFiles.contains(docFile)) {
                card.setCardBackgroundColor(
                    ContextCompat.getColor(itemView.context, R.color.app_surface_selected)
                )
                card.strokeColor = ContextCompat.getColor(itemView.context, R.color.app_accent)
            } else {
                card.setCardBackgroundColor(
                    ContextCompat.getColor(itemView.context, R.color.app_surface)
                )
                card.strokeColor = ContextCompat.getColor(itemView.context, R.color.app_outline)
            }
        }

        private fun showFileOptionsMenu(docFile: DocumentFile, view: View) {
            val context = itemView.context
            val popup = PopupMenu(context, view)

            popup.menu.apply {
                add("Open").setOnMenuItemClickListener { onFileAction(docFile, "open"); true }
                add("Edit").setOnMenuItemClickListener { onFileAction(docFile, "edit"); true }
                add("Rename").setOnMenuItemClickListener { onFileAction(docFile, "rename"); true }
                add("Delete").setOnMenuItemClickListener { onFileAction(docFile, "delete"); true }
            }

            try {
                val fieldPopup = PopupMenu::class.java.getDeclaredField("mPopup")
                fieldPopup.isAccessible = true
                val menuHelper = fieldPopup.get(popup)
                val classPopupHelper = Class.forName(menuHelper.javaClass.name)
                val methodGetPopup = classPopupHelper.getDeclaredMethod("getPopup")
                methodGetPopup.isAccessible = true
                val window = methodGetPopup.invoke(menuHelper) as? ListPopupWindow
                window?.setBackgroundDrawable(
                    AppCompatResources.getDrawable(context, R.drawable.popup_border)
                )
            } catch (_: Exception) {
            }

            popup.show()
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FileViewHolder {
        val binding = ItemFileListBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return FileViewHolder(binding)
    }

    override fun onBindViewHolder(holder: FileViewHolder, position: Int) {
        holder.bind(files[position])
    }

    override fun getItemCount(): Int = files.size

    fun updateFiles(newFiles: List<DocumentFile>) {
        val diffCallback = object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = files.size

            override fun getNewListSize(): Int = newFiles.size

            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                return files[oldItemPosition].uri == newFiles[newItemPosition].uri
            }

            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                val oldFile = files[oldItemPosition]
                val newFile = newFiles[newItemPosition]
                return oldFile.name == newFile.name &&
                    oldFile.lastModified() == newFile.lastModified() &&
                    oldFile.length() == newFile.length()
            }
        }

        val diffResult = DiffUtil.calculateDiff(diffCallback)
        files.clear()
        files.addAll(newFiles)
        selectedFiles.clear()
        isSelectionMode = false
        diffResult.dispatchUpdatesTo(this)
        onSelectionChanged?.invoke(emptySet())
    }

    fun getSelectedFiles(): Set<DocumentFile> = selectedFiles.toSet()

    fun clearSelection() {
        if (selectedFiles.isEmpty()) return

        val previousUris = selectedFiles.map { it.uri }.toSet()
        selectedFiles.clear()
        isSelectionMode = false
        notifySelectionStateChanged(previousUris)
        onSelectionChanged?.invoke(emptySet())
    }

    fun isInSelectionMode(): Boolean = isSelectionMode

    private fun toggleSelection(docFile: DocumentFile) {
        if (selectedFiles.contains(docFile)) {
            selectedFiles.remove(docFile)
        } else {
            selectedFiles.add(docFile)
        }

        if (selectedFiles.isEmpty()) {
            isSelectionMode = false
        }

        val position = files.indexOfFirst { it.uri == docFile.uri }
        if (position >= 0) {
            notifyItemChanged(position)
        }
        onSelectionChanged?.invoke(selectedFiles.toSet())
    }

    private fun notifySelectionStateChanged(previousUris: Set<android.net.Uri>) {
        files.forEachIndexed { index, file ->
            if (file.uri in previousUris) {
                notifyItemChanged(index)
            }
        }
    }

    private fun formatFileSize(bytes: Long): String {
        return when {
            bytes <= 0 -> "0 B"
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.2f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    private fun formatLastModified(timestamp: Long): String {
        return try {
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(timestamp))
        } catch (_: Exception) {
            "Unknown"
        }
    }
}
