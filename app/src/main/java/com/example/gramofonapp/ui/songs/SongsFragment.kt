package com.example.gramofonapp.ui.songs

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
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
        playerViewModel.createSongPlaylist(song.id)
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

        binding.songsRV.layoutManager = LinearLayoutManager(requireContext())
        binding.songsRV.adapter = songsAdapter

        viewLifecycleOwner.lifecycleScope.launch {
            playerViewModel.songs.collect { songs ->
                songsAdapter.submitList(songs)
            }
        }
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