package com.lms.hidratateapp.model.repository;

import android.util.Log;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.Source;
import com.lms.hidratateapp.model.HydrationTip;
import java.util.ArrayList;
import java.util.List;

public final class HydrationTipRepository {
    public interface Listener {
        void onSuccess(List<HydrationTip> tips);
        void onError(Exception error);
    }

    public void load(Listener listener) {
        FirebaseFirestore.getInstance().collection("hydration_tips")
                .orderBy("order").limit(20).get(Source.SERVER)
                .addOnSuccessListener(snapshot -> {
                    List<HydrationTip> tips = new ArrayList<>();
                    for (QueryDocumentSnapshot document : snapshot) {
                        String title = readText(document, "title");
                        String description = readText(document, "description");
                        Object order = document.get("order");
                        if (title.isEmpty() || description.isEmpty() || !(order instanceof Number)
                                || !Double.isFinite(((Number) order).doubleValue())) {
                            Log.w("HidrateAPP", "Consejo con campos inválidos: " + document.getId());
                            continue;
                        }
                        tips.add(new HydrationTip(document.getId(), title, description, (Number) order));
                    }
                    if (!snapshot.isEmpty() && tips.isEmpty()) {
                        listener.onError(new IllegalStateException("Ningún consejo tiene datos válidos."));
                    } else {
                        listener.onSuccess(tips);
                    }
                })
                .addOnFailureListener(listener::onError);
    }

    private static String readText(QueryDocumentSnapshot document, String field) {
        Object value = document.get(field);
        return value instanceof String ? ((String) value).trim() : "";
    }
}
