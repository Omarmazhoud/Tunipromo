package com.example.tunipromos;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.tunipromos.adapter.PromotionAdapter;
import com.example.tunipromos.model.Promotion;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.List;

public class MyPromotionsActivity extends AppCompatActivity {

    private RecyclerView myPromotionsRecyclerView;
    private PromotionAdapter promotionAdapter;
    private List<Promotion> promotionList;
    private FirebaseFirestore db;
    private String currentUserId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_promotions);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setTitle("Mes Promotions");
        toolbar.setNavigationOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        db = FirebaseFirestore.getInstance();
        currentUserId = FirebaseAuth.getInstance().getCurrentUser().getUid();

        myPromotionsRecyclerView = findViewById(R.id.myPromotionsRecyclerView);
        promotionList = new ArrayList<>();
        promotionAdapter = new PromotionAdapter(this, promotionList);
        
        myPromotionsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        myPromotionsRecyclerView.setAdapter(promotionAdapter);

        loadMyPromotions();
    }

    private void loadMyPromotions() {
        db.collection("promotions")
                .whereEqualTo("providerId", currentUserId)
                .get()
                .addOnSuccessListener(new OnSuccessListener<QuerySnapshot>() {
                    @Override
                    public void onSuccess(QuerySnapshot queryDocumentSnapshots) {
                        promotionList.clear();
                        for (QueryDocumentSnapshot document : queryDocumentSnapshots) {
                            Promotion promotion = document.toObject(Promotion.class);
                            promotionList.add(promotion);
                        }
                        promotionAdapter.notifyDataSetChanged();
                        
                        if (promotionList.isEmpty()) {
                            Toast.makeText(MyPromotionsActivity.this, "Aucune promotion trouvée", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .addOnFailureListener(new OnFailureListener() {
                    @Override
                    public void onFailure(@NonNull Exception e) {
                        Toast.makeText(MyPromotionsActivity.this, "Erreur : " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }
}
