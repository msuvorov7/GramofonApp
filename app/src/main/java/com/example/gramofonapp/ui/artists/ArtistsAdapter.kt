package com.example.gramofonapp.ui.artists

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.gramofonapp.R
import com.example.gramofonapp.databinding.ActivityArtistItemBinding

class ArtistsAdapter(var artists: List<String>): RecyclerView.Adapter<ArtistsAdapter.ViewHolder>() {
    private var onClickListener: OnClickListener? = null

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val view = inflater.inflate(R.layout.activity_artist_item, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int
    ) {
        holder.bind(artists[position])

        holder.itemView.setOnClickListener {
            onClickListener?.onClick(artists[position])
        }
    }

    override fun getItemCount(): Int {
        return artists.size
    }

    fun setOnClickListener(listener: OnClickListener?) {
        this.onClickListener = listener
    }

    interface OnClickListener {
        fun onClick(artist: String)
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val binding = ActivityArtistItemBinding.bind(view)

        fun bind(artist: String) = with(binding){
            tvArtist.text = artist
        }
    }

}