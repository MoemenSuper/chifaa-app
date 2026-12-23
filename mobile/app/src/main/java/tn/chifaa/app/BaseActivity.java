package tn.chifaa.app;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import androidx.activity.EdgeToEdge;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import java.util.function.Consumer;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import tn.chifaa.app.data.ApiClient;

/** Common to every activity: text size, screen capture protection, space for the system bars, network calls. */
public abstract class BaseActivity extends AppCompatActivity {

    /** Receives either a result, or the code and the readable message of an error. */
    public interface OnError {
        void failed(String code, int message);
    }

    @Override
    protected void attachBaseContext(Context base) {
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        configuration.fontScale *= ChifaaApp.of(base).session.textScale();
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }

    @Override
    protected void onCreate(@Nullable Bundle state) {
        EdgeToEdge.enable(this);
        super.onCreate(state);
        if (!BuildConfig.DEBUG) {
            // No screenshot, and a blank preview in the list of recent apps.
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    public ChifaaApp app() {
        return ChifaaApp.of(this);
    }

    /** Keeps the content of a view clear of the status bar, the navigation bar and the keyboard. */
    public static void avoidBars(View view, boolean top, boolean bottom) {
        // The padding of the layout file. Read at the first call, not before: asking for it earlier
        // makes Android settle left and right before it knows that the page is in Arabic.
        Rect own = new Rect(-1, 0, 0, 0);
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            if (own.left < 0) {
                own.set(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), v.getPaddingBottom());
            }
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(own.left + bars.left, own.top + (top ? bars.top : 0),
                    own.right + bars.right, own.bottom + (bottom ? bars.bottom : 0));
            return insets;
        });
        ViewCompat.requestApplyInsets(view);
    }

    /** Runs a request in the background. The answer is ignored if the screen that asked is gone. */
    public static <T> void run(Call<T> call, java.util.function.BooleanSupplier alive, Consumer<T> onSuccess, OnError onError) {
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(Call<T> c, Response<T> response) {
                if (!alive.getAsBoolean()) {
                    return;
                }
                if (response.isSuccessful()) {
                    onSuccess.accept(response.body());
                } else {
                    String code = ApiClient.errorCode(response);
                    onError.failed(code, ApiClient.message(code));
                }
            }

            @Override
            public void onFailure(Call<T> c, Throwable failure) {
                if (alive.getAsBoolean()) {
                    onError.failed("", ApiClient.message(failure));
                }
            }
        });
    }
}
