package com.example.gramofonapp.ui.songs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.gramofonapp.data.audio.AudioFile
import com.example.gramofonapp.data.audio.AudioViewModel
import com.example.gramofonapp.ui.songs.SongsAdapter
import com.example.gramofonapp.databinding.FragmentSongsBinding
import com.example.gramofonapp.player.ui.PlayerViewModel

class SongsFragment : Fragment() {
    private lateinit var binding: FragmentSongsBinding
    private val playerViewModel: PlayerViewModel by activityViewModels()
    private val audioViewModel: AudioViewModel by activityViewModels()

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

        binding.songsRV.layoutManager = LinearLayoutManager(this.context)
        binding.songsRV.adapter = audioViewModel.songsAdapter

        audioViewModel.songsAdapter.setOnClickListener(object : SongsAdapter.OnClickListener {
            override fun onClick(position: Int, song: AudioFile) {
                playerViewModel.playSong(song)
            }
        })
    }

    companion object {
        @JvmStatic
        fun newInstance() = SongsFragment()
    }
}