package com.example.gramofonapp.ui.songs

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.gramofonapp.data.audio.AudioFile
import com.example.gramofonapp.databinding.ActivityAudioItemBinding

class SongsAdapter(
    private val onItemClick: (AudioFile) -> Unit
) : ListAdapter<AudioFile, SongsAdapter.SongViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): SongViewHolder {
        val binding = ActivityAudioItemBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SongViewHolder(binding, onItemClick)
    }

    override fun onBindViewHolder(
        holder: SongViewHolder,
        position: Int
    ) {
        holder.bind(getItem(position))
    }

    class SongViewHolder(
        private val binding: ActivityAudioItemBinding,
        private val onItemClick: (AudioFile) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(song: AudioFile) {
            binding.apply {
                tvTitle.text = song.title
                tvArtist.text = song.artist

                // Обработка клика
                itemView.setOnClickListener { onItemClick(song) }
            }
        }
    }

    companion object {
        private val DiffCallback = object : DiffUtil.ItemCallback<AudioFile>() {
            override fun areItemsTheSame(oldItem: AudioFile, newItem: AudioFile): Boolean {
                return oldItem.id == newItem.id // Уникальность по ID
            }

            override fun areContentsTheSame(oldItem: AudioFile, newItem: AudioFile): Boolean {
                return oldItem == newItem // Полное сравнение
            }
        }
    }

}