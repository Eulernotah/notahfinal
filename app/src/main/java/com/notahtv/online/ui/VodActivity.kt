package com.notahtv.online.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.notahtv.online.R
import com.notahtv.online.data.SessionManager
import com.notahtv.online.data.XtreamApi
import com.notahtv.online.data.model.CategoryItem
import com.notahtv.online.data.model.VodStreamItem
import com.notahtv.online.databinding.ActivityMediaGridBinding
import com.notahtv.online.ui.adapter.CategoryAdapter
import com.notahtv.online.ui.adapter.PosterAdapter
import com.notahtv.online.ui.adapter.PosterCardItem
import kotlinx.coroutines.launch

class VodActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMediaGridBinding
    private lateinit var session: SessionManager
    private lateinit var categoryAdapter: CategoryAdapter
    private lateinit var posterAdapter: PosterAdapter

    private var allMovies: List<VodStreamItem> = emptyList()
    private var selectedCategoryId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMediaGridBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)
        binding.tvScreenTitle.text = getString(R.string.menu_movies)
        binding.btnBack.setOnClickListener { finish() }

        categoryAdapter = CategoryAdapter { category ->
            selectedCategoryId = category.categoryId
            applyFilter()
        }

        posterAdapter = PosterAdapter { item ->
            val dns = session.getDns().orEmpty()
            val user = session.getUsername().orEmpty()
            val pass = session.getPassword().orEmpty()
            val url = XtreamApi.buildVodStreamUrl(dns, user, pass, item.id, item.extension)

            val intent = Intent(this, PlayerActivity::class.java).apply {
                putExtra(PlayerActivity.EXTRA_URL, url)
                putExtra(PlayerActivity.EXTRA_TITLE, item.title)
                putExtra(PlayerActivity.EXTRA_IS_LIVE, false)
            }
            startActivity(intent)
        }

        binding.rvCategories.layoutManager = LinearLayoutManager(this)
        binding.rvCategories.adapter = categoryAdapter

        binding.rvMediaGrid.layoutManager = GridLayoutManager(this, 4)
        binding.rvMediaGrid.adapter = posterAdapter

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        loadMovies()
    }

    private fun loadMovies() {
        val dns = session.getDns() ?: return
        val user = session.getUsername() ?: return
        val pass = session.getPassword() ?: return

        binding.progressBar.visibility = View.VISIBLE
        lifecycleScope.launch {
            val categories = XtreamApi.getVodCategories(dns, user, pass)
            categoryAdapter.submitList(listOf(CategoryItem("", "Todos os Filmes")) + categories, "")

            allMovies = XtreamApi.getVodStreams(dns, user, pass)
            binding.progressBar.visibility = View.GONE
            applyFilter()
        }
    }

    private fun applyFilter() {
        val query = binding.etSearch.text.toString().trim().lowercase()
        val filtered = allMovies.filter { movie ->
            val matchCat = selectedCategoryId.isBlank() || movie.categoryId == selectedCategoryId
            val matchQuery = query.isBlank() || movie.name.lowercase().contains(query)
            matchCat && matchQuery
        }.map {
            PosterCardItem(
                id = it.streamId,
                title = it.name,
                imageUrl = it.streamIcon,
                extension = it.containerExtension
            )
        }
        posterAdapter.submitList(filtered)
    }
}
