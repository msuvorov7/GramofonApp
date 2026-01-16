package com.example.gramofonapp.ui.artists

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.gramofonapp.databinding.FragmentArtistsBinding
import com.example.gramofonapp.player.ui.MusicPlayerViewModel
import kotlinx.coroutines.launch

class ArtistsFragment : Fragment() {
    private lateinit var binding: FragmentArtistsBinding
    private val playerViewModel: MusicPlayerViewModel by activityViewModels()

    private val artistsAdapter = ArtistsAdapter { artist ->
        playerViewModel.createArtistPlaylist(artist)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        binding = FragmentArtistsBinding.inflate(inflater)
        return binding.root

    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.artistsRV.layoutManager = LinearLayoutManager(this.context)
        binding.artistsRV.adapter = artistsAdapter

        viewLifecycleOwner.lifecycleScope.launch {
            playerViewModel.artists.collect { artists ->
                artistsAdapter.submitList(artists)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Log.d("ArtistsFragment", "onResume")
    }

    companion object {
        @JvmStatic
        fun newInstance() = ArtistsFragment()
    }
}