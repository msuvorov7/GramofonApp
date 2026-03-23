package com.example.gramofonapp.ui.songs

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.RecyclerView
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.gramofonapp.databinding.FragmentSongsBinding
import com.example.gramofonapp.player.ui.MusicPlayerViewModel
import kotlinx.coroutines.launch

@UnstableApi
class SongsFragment : Fragment() {
    private lateinit var binding: FragmentSongsBinding
    private val playerViewModel: MusicPlayerViewModel by activityViewModels()

    private val songsAdapter = SongsAdapter { song ->
        playerViewModel.createSongPlaylist(song)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        binding = FragmentSongsBinding.inflate(inflater)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d("SongsFragment", "onViewCreated")

        val layoutManager = LinearLayoutManager(requireContext())
        binding.songsRV.layoutManager = layoutManager
        binding.songsRV.adapter = songsAdapter

        setupScrollListener(layoutManager)

        viewLifecycleOwner.lifecycleScope.launch {
            playerViewModel.songs.collect { songs ->
                songsAdapter.submitList(songs)
            }
        }
    }

    private fun setupScrollListener(layoutManager: LinearLayoutManager) {
        binding.songsRV.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)

                // dy > 0 означает, что мы скроллим ВНИЗ.
                // Если скроллим вверх, догружать ничего не нужно
                if (dy > 0) {
                    val visibleItemCount = layoutManager.childCount
                    val totalItemCount = layoutManager.itemCount
                    val pastVisibleItems = layoutManager.findFirstVisibleItemPosition()

                    // Если до конца списка осталось 5 элементов — пора грузить следующую порцию
                    if ((visibleItemCount + pastVisibleItems) >= totalItemCount - 5) {
                        playerViewModel.loadSongs(isReset = false)
                    }
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        Log.d("SongsFragment", "onResume")
    }

    companion object {
        @JvmStatic
        fun newInstance() = SongsFragment()
    }
}