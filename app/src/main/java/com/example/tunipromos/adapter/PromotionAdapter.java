package com.example.tunipromos.adapter;

import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.tunipromos.AddPromotionActivity;
import com.example.tunipromos.R;
import com.example.tunipromos.model.Promotion;
import com.example.tunipromos.model.User;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.List;

public class PromotionAdapter extends RecyclerView.Adapter<PromotionAdapter.ViewHolder> {

    private Context context;
    private List<Promotion> promotionList;
    private String currentUserId;
    private boolean isUserRole = false; // Pour savoir si on affiche les favoris
    private boolean isFavoritesPage = false; // Nouvelle variable pour savoir si on est dans les favoris

    public PromotionAdapter(Context context, List<Promotion> promotionList) {
        this.context = context;
        this.promotionList = promotionList;
        this.currentUserId = FirebaseAuth.getInstance().getCurrentUser().getUid();
        checkUserRole();
    }

    // Constructeur supplémentaire pour la page des favoris
    public PromotionAdapter(Context context, List<Promotion> promotionList, boolean isFavoritesPage) {
        this.context = context;
        this.promotionList = promotionList;
        this.currentUserId = FirebaseAuth.getInstance().getCurrentUser().getUid();
        this.isFavoritesPage = isFavoritesPage;
        // Si on est sur la page favoris, on est forcément un user
        if (isFavoritesPage) {
            this.isUserRole = true;
        } else {
            checkUserRole();
        }
    }

    private void checkUserRole() {
        FirebaseFirestore.getInstance().collection("users").document(currentUserId).get()
                .addOnSuccessListener(new OnSuccessListener<DocumentSnapshot>() {
                    @Override
                    public void onSuccess(DocumentSnapshot documentSnapshot) {
                        if (documentSnapshot.exists()) {
                            User user = documentSnapshot.toObject(User.class);
                            if (user != null && "user".equals(user.getRole())) {
                                isUserRole = true;
                                notifyDataSetChanged(); // Rafraichir pour afficher les étoiles
                            }
                        }
                    }
                });
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_promotion, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Promotion promotion = promotionList.get(position);

        holder.titleTextView.setText(promotion.getTitle());
        holder.categoryTextView.setText(promotion.getCategory());
        holder.priceAfterTextView.setText(String.format("%.2f DT", promotion.getPriceAfter()));
        holder.priceBeforeTextView.setText(String.format("%.2f DT", promotion.getPriceBefore()));
        holder.priceBeforeTextView.setPaintFlags(holder.priceBeforeTextView.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        holder.validityTextView.setText("Valide jusqu'au " + promotion.getEndDate());

        if (promotion.getImageUrl() != null && !promotion.getImageUrl().isEmpty()) {
            String imageUrl = promotion.getImageUrl();
            
            if (imageUrl.startsWith("http")) {
                // C'est une URL classique
                Glide.with(context)
                        .load(imageUrl)
                        .placeholder(R.drawable.ic_launcher_background)
                        .into(holder.promoImageView);
            } else {
                // C'est probablement du Base64
                try {
                    byte[] decodedString = Base64.decode(imageUrl, Base64.DEFAULT);
                    Glide.with(context)
                            .load(decodedString)
                            .placeholder(R.drawable.ic_launcher_background)
                            .into(holder.promoImageView);
                } catch (Exception e) {
                    e.printStackTrace();
                    holder.promoImageView.setImageResource(R.drawable.ic_launcher_background);
                }
            }
        } else {
             holder.promoImageView.setImageResource(R.drawable.ic_launcher_background);
        }

        // Gestion bouton Options (Fournisseur) - Uniquement si on n'est pas sur la page favoris
        if (!isFavoritesPage && currentUserId != null && currentUserId.equals(promotion.getProviderId())) {
            holder.optionsButton.setVisibility(View.VISIBLE);
            holder.optionsButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showPopupMenu(v, promotion, holder.getAdapterPosition());
                }
            });
        } else {
            holder.optionsButton.setVisibility(View.GONE);
        }

        // Gestion bouton Favoris (Utilisateur)
        if (isUserRole) {
            holder.favoriteButton.setVisibility(View.VISIBLE);
            
            // Si on est dans la page Favoris, on change l'icône pour indiquer "Supprimer"
            if (isFavoritesPage) {
                holder.favoriteButton.setImageResource(android.R.drawable.ic_menu_delete); // Ou une icône de poubelle si dispo
                holder.favoriteButton.setOnClickListener(v -> removeFromFavorites(promotion, holder.getAdapterPosition()));
            } else {
                // Comportement normal : Ajout aux favoris
                holder.favoriteButton.setImageResource(android.R.drawable.star_off); // Icône étoile vide par défaut
                holder.favoriteButton.setOnClickListener(v -> addToFavorites(promotion));
            }
        } else {
            holder.favoriteButton.setVisibility(View.GONE);
        }
    }

    private void addToFavorites(Promotion promotion) {
        FirebaseFirestore.getInstance().collection("users").document(currentUserId)
                .collection("favorites").document(promotion.getPromoId())
                .set(promotion)
                .addOnSuccessListener(new OnSuccessListener<Void>() {
                    @Override
                    public void onSuccess(Void aVoid) {
                        Toast.makeText(context, "Ajouté aux favoris !", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void removeFromFavorites(Promotion promotion, int position) {
        FirebaseFirestore.getInstance().collection("users").document(currentUserId)
                .collection("favorites").document(promotion.getPromoId())
                .delete()
                .addOnSuccessListener(new OnSuccessListener<Void>() {
                    @Override
                    public void onSuccess(Void aVoid) {
                        promotionList.remove(position);
                        notifyItemRemoved(position);
                        notifyItemRangeChanged(position, promotionList.size());
                        Toast.makeText(context, "Retiré des favoris", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void showPopupMenu(View view, final Promotion promotion, final int position) {
        PopupMenu popup = new PopupMenu(context, view);
        popup.getMenuInflater().inflate(R.menu.promotion_options_menu, popup.getMenu());
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                int id = item.getItemId();
                if (id == R.id.action_edit) {
                    Intent intent = new Intent(context, AddPromotionActivity.class);
                    intent.putExtra("PROMOTION_ID", promotion.getPromoId());
                    intent.putExtra("IS_EDIT_MODE", true);
                    context.startActivity(intent);
                    return true;
                } else if (id == R.id.action_delete) {
                    deletePromotion(promotion.getPromoId(), position);
                    return true;
                }
                return false;
            }
        });
        popup.show();
    }

    private void deletePromotion(String promoId, final int position) {
        FirebaseFirestore.getInstance().collection("promotions").document(promoId)
                .delete()
                .addOnSuccessListener(new OnSuccessListener<Void>() {
                    @Override
                    public void onSuccess(Void aVoid) {
                        promotionList.remove(position);
                        notifyItemRemoved(position);
                        notifyItemRangeChanged(position, promotionList.size());
                        Toast.makeText(context, "Promotion supprimée", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(new OnFailureListener() {
                    @Override
                    public void onFailure(@NonNull Exception e) {
                        Toast.makeText(context, "Erreur lors de la suppression", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    @Override
    public int getItemCount() {
        return promotionList.size();
    }

    public class ViewHolder extends RecyclerView.ViewHolder {
        ImageView promoImageView;
        ImageButton optionsButton, favoriteButton;
        TextView titleTextView, categoryTextView, priceAfterTextView, priceBeforeTextView, validityTextView;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            promoImageView = itemView.findViewById(R.id.promoImageView);
            optionsButton = itemView.findViewById(R.id.optionsButton);
            favoriteButton = itemView.findViewById(R.id.favoriteButton);
            titleTextView = itemView.findViewById(R.id.titleTextView);
            categoryTextView = itemView.findViewById(R.id.categoryTextView);
            priceAfterTextView = itemView.findViewById(R.id.priceAfterTextView);
            priceBeforeTextView = itemView.findViewById(R.id.priceBeforeTextView);
            validityTextView = itemView.findViewById(R.id.validityTextView);
        }
    }
}
