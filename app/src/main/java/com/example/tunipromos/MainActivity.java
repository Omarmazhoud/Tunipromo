package com.example.tunipromos;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.tunipromos.adapter.PromotionAdapter;
import com.example.tunipromos.model.Promotion;
import com.example.tunipromos.model.User;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.messaging.FirebaseMessaging;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private TextView welcomeTextView;
    private ExtendedFloatingActionButton addPromoFab;
    private RecyclerView promotionsRecyclerView;
    private PromotionAdapter promotionAdapter;
    
    private List<Promotion> allPromotionsList;
    private List<Promotion> displayedPromotionsList;
    
    private SearchView searchView;
    private ChipGroup filterChipGroup;
    
    private boolean isProvider = false;
    private Menu menu;

    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (!isGranted) {
                    Toast.makeText(this, "Notifications désactivées", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        initViews();
        setupRecyclerView();
        checkUserRole(currentUser.getUid());
        // listenForPromotions est maintenant appelé dans checkUserRole si c'est un utilisateur
        setupSearchAndFilters();
        subscribeToNotifications();
        askNotificationPermission();
    }
    
    private void initViews() {
        welcomeTextView = findViewById(R.id.welcomeTextView);
        addPromoFab = findViewById(R.id.addPromoFab);
        promotionsRecyclerView = findViewById(R.id.promotionsRecyclerView);
        searchView = findViewById(R.id.searchView);
        filterChipGroup = findViewById(R.id.filterChipGroup);
        if (mAuth.getCurrentUser() != null && mAuth.getCurrentUser().getEmail() != null) {
            welcomeTextView.setText("Bienvenue, " + mAuth.getCurrentUser().getEmail());
        }
    }
    
    private void setupRecyclerView() {
        allPromotionsList = new ArrayList<>();
        displayedPromotionsList = new ArrayList<>();
        promotionAdapter = new PromotionAdapter(this, displayedPromotionsList);
        promotionsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        promotionsRecyclerView.setAdapter(promotionAdapter);

        promotionsRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 0 && addPromoFab.isExtended()) addPromoFab.shrink();
                else if (dy < 0 && !addPromoFab.isExtended()) addPromoFab.extend();
            }
        });
        
        addPromoFab.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, AddPromotionActivity.class)));
    }

    private void listenForPromotions() {
        // Suppression du tri orderBy pour éviter les erreurs d'index et de format de date
        db.collection("promotions")
                .addSnapshotListener(new EventListener<QuerySnapshot>() {
                    @Override
                    public void onEvent(@Nullable QuerySnapshot snapshots, @Nullable FirebaseFirestoreException e) {
                        if (e != null) {
                            Log.w(TAG, "Listen failed.", e);
                            return;
                        }

                        allPromotionsList.clear();
                        if (snapshots != null) {
                            for (DocumentSnapshot doc : snapshots) {
                                try {
                                    Promotion promotion = doc.toObject(Promotion.class);
                                    if (promotion != null) {
                                        if (promotion.getPromoId() == null) {
                                            promotion.setPromoId(doc.getId());
                                        }
                                        // Vérification de la date d'expiration
                                        if (!isPromotionExpired(promotion.getEndDate())) {
                                            allPromotionsList.add(promotion);
                                        }
                                    }
                                } catch (Exception ex) {
                                    Log.e(TAG, "Error parsing promotion", ex);
                                }
                            }
                        }
                        Log.d(TAG, "Promotions chargées: " + allPromotionsList.size());
                        
                        // Appliquer le filtre actuel
                        filterList(searchView.getQuery().toString(), filterChipGroup.getCheckedChipId());
                    }
                });
    }
    
    // Méthode pour vérifier si la promotion est expirée
    private boolean isPromotionExpired(String endDateStr) {
        if (endDateStr == null) return false;
        try {
            // Format dd/MM/yyyy comme dans AddPromotionActivity
            // Adaptez selon le format exact (d/M/yyyy ou dd/MM/yyyy)
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
            Date endDate = sdf.parse(endDateStr);
            
            // On compare en ignorant l'heure, juste la date
            if (endDate != null) {
                // Pour permettre l'affichage LE jour même, on accepte si la date est >= aujourd'hui à 00:00
                Calendar calToday = Calendar.getInstance();
                calToday.set(Calendar.HOUR_OF_DAY, 0);
                calToday.set(Calendar.MINUTE, 0);
                calToday.set(Calendar.SECOND, 0);
                calToday.set(Calendar.MILLISECOND, 0);
                
                return endDate.before(calToday.getTime());
            }
        } catch (Exception e) {
            // Si le format échoue, on essaie l'autre format possible
            try {
                 SimpleDateFormat sdf2 = new SimpleDateFormat("d/M/yyyy", Locale.getDefault());
                 Date endDate2 = sdf2.parse(endDateStr);
                 Calendar calToday = Calendar.getInstance();
                 calToday.set(Calendar.HOUR_OF_DAY, 0);
                 calToday.set(Calendar.MINUTE, 0);
                 calToday.set(Calendar.SECOND, 0);
                 calToday.set(Calendar.MILLISECOND, 0);
                 return endDate2.before(calToday.getTime());
            } catch (Exception e2) {
                Log.e(TAG, "Erreur parsing date: " + endDateStr, e);
            }
        }
        return false;
    }

    private void setupSearchAndFilters() {
        searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override public boolean onQueryTextSubmit(String query) { return false; }
            @Override public boolean onQueryTextChange(String newText) {
                filterList(newText, filterChipGroup.getCheckedChipId());
                return false;
            }
        });

        filterChipGroup.setOnCheckedChangeListener((group, checkedId) -> filterList(searchView.getQuery().toString(), checkedId));
    }

    private void filterList(String query, int checkedChipId) {
        displayedPromotionsList.clear();

        for (Promotion promo : allPromotionsList) {
            // Gestion des nulls
            String title = promo.getTitle() != null ? promo.getTitle().toLowerCase() : "";
            String category = promo.getCategory() != null ? promo.getCategory().toLowerCase() : "";
            String q = query != null ? query.toLowerCase() : "";

            boolean matchesSearch = TextUtils.isEmpty(q) || title.contains(q) || category.contains(q);

            boolean matchesDate = true;
            if (checkedChipId == R.id.chipToday) {
                String currentToday = java.text.DateFormat.getDateInstance().format(new Date());
                matchesDate = promo.getStartDate() != null && promo.getStartDate().equals(currentToday);
            }

            if (matchesSearch && matchesDate) {
                displayedPromotionsList.add(promo);
            }
        }
        promotionAdapter.notifyDataSetChanged();
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private void subscribeToNotifications() {
        FirebaseMessaging.getInstance().subscribeToTopic("all_promotions");
    }

    private void checkUserRole(String userId) {
        db.collection("users").document(userId).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        User user = documentSnapshot.toObject(User.class);
                        isProvider = user != null && "provider".equals(user.getRole());
                        
                        addPromoFab.setVisibility(isProvider ? View.VISIBLE : View.GONE);
                        invalidateOptionsMenu();
                        
                        // Si c'est un fournisseur, on n'affiche pas la liste principale
                        // Si c'est un utilisateur, on charge les promotions
                        if (isProvider) {
                            // On masque la liste et les filtres pour le fournisseur
                            promotionsRecyclerView.setVisibility(View.GONE);
                            searchView.setVisibility(View.GONE);
                            filterChipGroup.setVisibility(View.GONE);
                            welcomeTextView.setText("Bienvenue Fournisseur " + mAuth.getCurrentUser().getEmail() + " \nGérez vos promotions via le menu.");
                        } else {
                            promotionsRecyclerView.setVisibility(View.VISIBLE);
                            searchView.setVisibility(View.VISIBLE);
                            filterChipGroup.setVisibility(View.VISIBLE);
                            if (mAuth.getCurrentUser().getEmail() != null) {
                                welcomeTextView.setText("Bienvenue, " + mAuth.getCurrentUser().getEmail());
                            }
                            listenForPromotions(); // Chargement uniquement pour les utilisateurs
                        }
                    } else {
                        Toast.makeText(MainActivity.this, "Erreur : profil utilisateur introuvable", Toast.LENGTH_LONG).show();
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error getting user role", e);
                    Toast.makeText(MainActivity.this, "Erreur connexion base de données", Toast.LENGTH_SHORT).show();
                });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        this.menu = menu;
        return true;
    }
    
    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem myPromosItem = menu.findItem(R.id.action_my_promotions);
        MenuItem favoritesItem = menu.findItem(R.id.action_favorites);
        MenuItem notificationsItem = menu.findItem(R.id.action_notifications);
        
        if (myPromosItem != null && favoritesItem != null) {
            myPromosItem.setVisible(isProvider);
            favoritesItem.setVisible(!isProvider);
        }
        
        // Masquer l'icône de notification pour les fournisseurs
        if (notificationsItem != null) {
            notificationsItem.setVisible(!isProvider);
        }
        
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.action_logout) {
            mAuth.signOut();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return true;
        } else if (itemId == R.id.action_notifications) {
            startActivity(new Intent(this, NotificationsActivity.class));
            return true;
        } else if (itemId == R.id.action_profile) {
            startActivity(new Intent(this, ProfileActivity.class));
            return true;
        } else if (itemId == R.id.action_my_promotions) {
            startActivity(new Intent(this, MyPromotionsActivity.class));
            return true;
        } else if (itemId == R.id.action_favorites) {
            startActivity(new Intent(this, FavoritesActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
