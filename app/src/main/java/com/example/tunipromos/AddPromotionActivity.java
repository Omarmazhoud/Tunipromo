package com.example.tunipromos;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Base64;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.example.tunipromos.model.NotificationModel;
import com.example.tunipromos.model.Promotion;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AddPromotionActivity extends AppCompatActivity {

    private static final String TAG = "AddPromotionActivity";

    private TextView headerTitle;
    private TextInputEditText titleEditText, descriptionEditText, priceBeforeEditText, priceAfterEditText, categoryEditText, endDateEditText;
    private ImageView promoImageView;
    private Button addImageButton, publishButton;
    private ProgressBar progressBar;

    private Uri imageUri;
    private String existingImageUrl; // Peut contenir une URL ou du Base64
    private FirebaseFirestore db;
    private FirebaseAuth mAuth;

    private ActivityResultLauncher<String> mGetContent;
    private ActivityResultLauncher<String> requestPermissionLauncher;

    private boolean isEditMode = false;
    private String promotionIdToEdit = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_promotion);

        db = FirebaseFirestore.getInstance();
        mAuth = FirebaseAuth.getInstance();

        headerTitle = findViewById(R.id.headerTitle);
        titleEditText = findViewById(R.id.titleEditText);
        descriptionEditText = findViewById(R.id.descriptionEditText);
        priceBeforeEditText = findViewById(R.id.priceBeforeEditText);
        priceAfterEditText = findViewById(R.id.priceAfterEditText);
        categoryEditText = findViewById(R.id.categoryEditText);
        endDateEditText = findViewById(R.id.endDateEditText);
        promoImageView = findViewById(R.id.promoImageView);
        addImageButton = findViewById(R.id.addImageButton);
        publishButton = findViewById(R.id.publishButton);
        progressBar = findViewById(R.id.progressBar);

        if (getIntent().hasExtra("IS_EDIT_MODE") && getIntent().getBooleanExtra("IS_EDIT_MODE", false)) {
            isEditMode = true;
            promotionIdToEdit = getIntent().getStringExtra("PROMOTION_ID");
            headerTitle.setText("Modifier la promotion");
            publishButton.setText("Mettre à jour");
            loadPromotionData(promotionIdToEdit);
        }

        mGetContent = registerForActivityResult(new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null) {
                        imageUri = uri;
                        promoImageView.setImageURI(uri);
                    }
                });

        requestPermissionLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
            if (isGranted) {
                mGetContent.launch("image/*");
            } else {
                Toast.makeText(this, "Permission requise pour sélectionner une image", Toast.LENGTH_SHORT).show();
            }
        });

        addImageButton.setOnClickListener(v -> checkPermissionAndPickImage());
        endDateEditText.setOnClickListener(v -> showDatePicker());

        publishButton.setOnClickListener(v -> {
            if (isEditMode) {
                updatePromotion();
            } else {
                publishPromotion();
            }
        });
    }

    private void checkPermissionAndPickImage() {
        String permission;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permission = Manifest.permission.READ_MEDIA_IMAGES;
        } else {
            permission = Manifest.permission.READ_EXTERNAL_STORAGE;
        }

        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            mGetContent.launch("image/*");
        } else {
            requestPermissionLauncher.launch(permission);
        }
    }

    private void loadPromotionData(String promoId) {
        progressBar.setVisibility(View.VISIBLE);
        db.collection("promotions").document(promoId).get()
                .addOnSuccessListener(documentSnapshot -> {
                    progressBar.setVisibility(View.GONE);
                    if (documentSnapshot.exists()) {
                        Promotion promo = documentSnapshot.toObject(Promotion.class);
                        if (promo != null) {
                            titleEditText.setText(promo.getTitle());
                            descriptionEditText.setText(promo.getDescription());
                            priceBeforeEditText.setText(String.valueOf(promo.getPriceBefore()));
                            priceAfterEditText.setText(String.valueOf(promo.getPriceAfter()));
                            categoryEditText.setText(promo.getCategory());
                            endDateEditText.setText(promo.getEndDate());
                            existingImageUrl = promo.getImageUrl();

                            if (existingImageUrl != null && !existingImageUrl.isEmpty()) {
                                // Vérifier si c'est une URL http ou du Base64
                                if (existingImageUrl.startsWith("http")) {
                                    Glide.with(AddPromotionActivity.this).load(existingImageUrl).into(promoImageView);
                                } else {
                                    // C'est du Base64
                                    try {
                                        byte[] decodedString = Base64.decode(existingImageUrl, Base64.DEFAULT);
                                        Glide.with(AddPromotionActivity.this).load(decodedString).into(promoImageView);
                                    } catch (IllegalArgumentException e) {
                                        e.printStackTrace();
                                    }
                                }
                            }
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(AddPromotionActivity.this, "Erreur chargement: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    finish();
                });
    }

    private void showDatePicker() {
        final Calendar c = Calendar.getInstance();
        DatePickerDialog datePickerDialog = new DatePickerDialog(this,
                (view, year, monthOfYear, dayOfMonth) -> endDateEditText.setText(dayOfMonth + "/" + (monthOfYear + 1) + "/" + year),
                c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        datePickerDialog.show();
    }

    // Convertit l'URI en chaîne Base64
    private String encodeImageToBase64(Uri imageUri) {
        try {
            InputStream imageStream = getContentResolver().openInputStream(imageUri);
            Bitmap selectedImage = BitmapFactory.decodeStream(imageStream);
            
            // Redimensionner l'image pour qu'elle ne soit pas trop lourde (Max 800px)
            Bitmap resizedBitmap = getResizedBitmap(selectedImage, 800);
            
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            // Compression JPEG à 60% de qualité
            resizedBitmap.compress(Bitmap.CompressFormat.JPEG, 60, baos);
            byte[] b = baos.toByteArray();
            return Base64.encodeToString(b, Base64.DEFAULT);
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    private Bitmap getResizedBitmap(Bitmap image, int maxSize) {
        int width = image.getWidth();
        int height = image.getHeight();

        float bitmapRatio = (float) width / (float) height;
        if (bitmapRatio > 1) {
            width = maxSize;
            height = (int) (width / bitmapRatio);
        } else {
            height = maxSize;
            width = (int) (height * bitmapRatio);
        }
        return Bitmap.createScaledBitmap(image, width, height, true);
    }

    private void updatePromotion() {
        final String title = titleEditText.getText().toString();
        if (TextUtils.isEmpty(title)) {
            Toast.makeText(this, "Titre requis", Toast.LENGTH_SHORT).show();
            return;
        }

        progressBar.setVisibility(View.VISIBLE);
        publishButton.setEnabled(false);

        String finalImageString = existingImageUrl;
        
        if (imageUri != null) {
            String base64Image = encodeImageToBase64(imageUri);
            if (base64Image != null) {
                finalImageString = base64Image;
            }
        }

        updateFirestoreData(promotionIdToEdit, finalImageString);
    }

    private void updateFirestoreData(String promoId, String imageString) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("title", titleEditText.getText().toString());
        updates.put("description", descriptionEditText.getText().toString());
        updates.put("priceBefore", Double.parseDouble(priceBeforeEditText.getText().toString()));
        updates.put("priceAfter", Double.parseDouble(priceAfterEditText.getText().toString()));
        updates.put("category", categoryEditText.getText().toString());
        updates.put("endDate", endDateEditText.getText().toString());
        updates.put("imageUrl", imageString);

        db.collection("promotions").document(promoId).update(updates)
                .addOnSuccessListener(aVoid -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(AddPromotionActivity.this, "Promotion mise à jour", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    publishButton.setEnabled(true);
                    Toast.makeText(AddPromotionActivity.this, "Erreur update: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void publishPromotion() {
        final String title = titleEditText.getText().toString();
        final String priceBeforeStr = priceBeforeEditText.getText().toString();
        final String priceAfterStr = priceAfterEditText.getText().toString();

        if (TextUtils.isEmpty(title) || TextUtils.isEmpty(priceBeforeStr) || TextUtils.isEmpty(priceAfterStr) || imageUri == null) {
            Toast.makeText(this, "Veuillez remplir tous les champs et ajouter une image", Toast.LENGTH_SHORT).show();
            return;
        }

        progressBar.setVisibility(View.VISIBLE);
        publishButton.setEnabled(false);

        // Conversion de l'image en Base64
        String base64Image = encodeImageToBase64(imageUri);
        
        if (base64Image == null) {
            progressBar.setVisibility(View.GONE);
            publishButton.setEnabled(true);
            Toast.makeText(this, "Erreur lors du traitement de l'image", Toast.LENGTH_SHORT).show();
            return;
        }

        String promoId = UUID.randomUUID().toString();
        savePromotionToFirestore(promoId, base64Image);
    }

    private void savePromotionToFirestore(String promoId, String imageString) {
        String providerId = mAuth.getCurrentUser().getUid();
        String title = titleEditText.getText().toString();
        
        Promotion promotion = new Promotion(
                promoId,
                title,
                descriptionEditText.getText().toString(),
                Double.parseDouble(priceBeforeEditText.getText().toString()),
                Double.parseDouble(priceAfterEditText.getText().toString()),
                categoryEditText.getText().toString(),
                providerId,
                java.text.DateFormat.getDateInstance().format(new java.util.Date()),
                endDateEditText.getText().toString(),
                imageString // On stocke la longue chaîne de caractères ici
        );

        db.collection("promotions").document(promoId).set(promotion)
                .addOnSuccessListener(aVoid -> {
                    sendNotificationToAllUsers(title);
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(AddPromotionActivity.this, "Promotion publiée avec succès", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    publishButton.setEnabled(true);
                    Toast.makeText(AddPromotionActivity.this, "Erreur Firestore: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void sendNotificationToAllUsers(String promoTitle) {
        NotificationModel notification = new NotificationModel(
                "Nouvelle Promotion !",
                "Découvrez la nouvelle offre : " + promoTitle,
                new Timestamp(new Date())
        );

        db.collection("users").whereEqualTo("role", "user").get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    Log.d(TAG, "Nombre d'utilisateurs trouvés à notifier: " + queryDocumentSnapshots.size());
                    for (QueryDocumentSnapshot document : queryDocumentSnapshots) {
                        String userId = document.getId();
                        db.collection("users").document(userId).collection("notifications")
                                .add(notification)
                                .addOnSuccessListener(v -> Log.d(TAG, "Notification envoyée à " + userId))
                                .addOnFailureListener(e -> Log.e(TAG, "Erreur notif pour " + userId, e));
                    }
                })
                .addOnFailureListener(e -> Log.e(TAG, "Erreur récupération users pour notif", e));
    }
}
