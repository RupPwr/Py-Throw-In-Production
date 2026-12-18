package com.pythrow.arm.ui.activities

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.pythrow.arm.MainActivity
import com.pythrow.arm.core.AppOptimizer
import com.pythrow.arm.databinding.ActivityExamplesBinding
import com.pythrow.arm.ui.adapters.Example
import com.pythrow.arm.ui.adapters.ExampleAdapter
import com.pythrow.arm.utils.ExamplesData

class ExamplesActivity : AppCompatActivity() {

    private enum class SortMode {
        RELEVANCE,
        NAME,
        LEVEL
    }

    private lateinit var binding: ActivityExamplesBinding
    private lateinit var exampleAdapter: ExampleAdapter

    private var allExamples: List<Example> = emptyList()
    private var visibleExamples: List<Example> = emptyList()
    private var currentQuery = ""
    private var currentSortMode = SortMode.RELEVANCE

    private val searchDebounceKey = "examples_search"
    private val levelOrder = mapOf(
        "Beginner" to 0,
        "Intermediate" to 1,
        "Advanced" to 2
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityExamplesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupToolbar()
        setupRecyclerView()
        setupListeners()
        loadExamples()
    }

    private fun setupToolbar() {
        binding.btnBack.setOnClickListener { finish() }
    }

    private fun setupRecyclerView() {
        exampleAdapter = ExampleAdapter(emptyList()) { example ->
            loadExampleToEditor(example)
        }

        binding.exampleRecyclerView.apply {
            layoutManager = LinearLayoutManager(this@ExamplesActivity)
            adapter = exampleAdapter
            setHasFixedSize(true)
        }
    }

    private fun setupListeners() {
        binding.btnSortName.setOnClickListener {
            currentSortMode = SortMode.NAME
            renderExamples()
        }

        binding.btnSortDifficulty.setOnClickListener {
            currentSortMode = SortMode.LEVEL
            renderExamples()
        }

        binding.btnRefreshExamples.setOnClickListener {
            loadExamples()
        }

        binding.searchFiles.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun afterTextChanged(s: Editable?) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                AppOptimizer.smartDebounce(searchDebounceKey, 250L) {
                    currentQuery = s?.toString().orEmpty()
                    currentSortMode = if (currentQuery.isBlank()) {
                        currentSortMode
                    } else {
                        SortMode.RELEVANCE
                    }
                    renderExamples()
                }
            }
        })

        binding.btnClearSearch.setOnClickListener {
            binding.searchFiles.setText("")
        }
    }

    private fun loadExamples() {
        allExamples = ExamplesData.getAllExamples()
        renderExamples()
    }

    private fun renderExamples() {
        val normalizedQuery = currentQuery.trim()
        val filtered = if (normalizedQuery.isBlank()) {
            allExamples
        } else {
            searchExamples(normalizedQuery)
        }

        visibleExamples = when (currentSortMode) {
            SortMode.RELEVANCE -> filtered
            SortMode.NAME -> filtered.sortedBy { it.title.lowercase() }
            SortMode.LEVEL -> filtered.sortedWith(
                compareBy<Example> { levelOrder[it.level] ?: Int.MAX_VALUE }
                    .thenBy { it.title.lowercase() }
            )
        }

        exampleAdapter.updateExamples(visibleExamples)
        updateEmptyState()
    }

    private fun searchExamples(query: String): List<Example> {
        val normalizedQuery = query.lowercase()

        return allExamples
            .mapNotNull { example ->
                val score = calculateSearchScore(example, normalizedQuery)
                if (score == Int.MAX_VALUE) {
                    null
                } else {
                    example to score
                }
            }
            .sortedWith(
                compareBy<Pair<Example, Int>> { it.second }
                    .thenBy { it.first.title.length }
                    .thenBy { it.first.title.lowercase() }
            )
            .map { it.first }
    }

    private fun calculateSearchScore(example: Example, query: String): Int {
        val title = example.title.lowercase()
        val category = example.category.lowercase()
        val level = example.level.lowercase()
        val description = example.description.lowercase()
        val code = example.code.lowercase()
        val tags = example.tags.map { it.lowercase() }

        return when {
            title == query -> 0
            title.startsWith(query) -> 1
            title.contains(query) -> 2
            tags.any { it == query } -> 3
            category == query -> 4
            level == query -> 5
            description.startsWith(query) -> 6
            tags.any { it.contains(query) } -> 7
            category.contains(query) -> 8
            description.contains(query) -> 9
            code.contains(query) -> 10
            else -> Int.MAX_VALUE
        }
    }

    private fun updateEmptyState() {
        val isEmpty = visibleExamples.isEmpty()
        binding.emptyStateContainer.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.exampleRecyclerView.visibility = if (isEmpty) View.GONE else View.VISIBLE
    }

    private fun loadExampleToEditor(example: Example) {
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra("example_code", example.code)
            putExtra("example_title", example.title)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
        finish()
    }

    override fun onStop() {
        AppOptimizer.cancel(searchDebounceKey)
        super.onStop()
    }
}
