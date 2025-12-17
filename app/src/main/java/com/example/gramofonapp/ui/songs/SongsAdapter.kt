package com.example.gramofonapp.ui.songs

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.gramofonapp.R
import com.example.gramofonapp.data.audio.AudioFile
import com.example.gramofonapp.databinding.ActivityAudioItemBinding

class SongsAdapter(var songs: MutableList<AudioFile>): RecyclerView.Adapter<SongsAdapter.ViewHolder>() {
    private var onClickListener: OnClickListener? = null

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val view = inflater.inflate(R.layout.activity_audio_item, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int
    ) {
        holder.bind(songs[position])

        holder.itemView.setOnClickListener {
            onClickListener?.onClick(position, songs[position])
        }
    }

    override fun getItemCount(): Int {
        return songs.size
    }

    fun setOnClickListener(listener: OnClickListener?) {
        this.onClickListener = listener
    }

    interface OnClickListener {
        fun onClick(position: Int, song: AudioFile)
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val binding = ActivityAudioItemBinding.bind(view)

        fun bind(audio: AudioFile) = with(binding){
            tvTitle.text = audio.title
            tvArtist.text = audio.artist
        }
    }

}