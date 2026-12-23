package tn.chifaa.app.data;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.ResponseBody;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import tn.chifaa.app.BuildConfig;
import tn.chifaa.app.R;

/** Builds the {@link Api} and explains its errors. */
public final class ApiClient {
    /** Version of the consent texts written in strings.xml. Change both together with the API setting. */
    public static final String CONSENT_VERSION = "v1.0";
    public static final Gson JSON = new GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();

    public static Api create(Session session) {
        OkHttpClient http = new OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .addInterceptor(chain -> {
                    Request.Builder request = chain.request().newBuilder();
                    String token = session.token();
                    if (token != null) {
                        request.header("Authorization", "Bearer " + token);
                    }
                    return chain.proceed(request.build());
                }).build();
        return new Retrofit.Builder().baseUrl(BuildConfig.API_URL).client(http)
                .addConverterFactory(GsonConverterFactory.create(JSON)).build().create(Api.class);
    }

    /** Reads the stable error code sent by the API, or an empty text. */
    public static String errorCode(Response<?> response) {
        try (ResponseBody body = response.errorBody()) {
            Models.ErrorBody error = body == null ? null : JSON.fromJson(body.charStream(), Models.ErrorBody.class);
            return error == null || error.error == null ? "" : error.error;
        } catch (JsonParseException e) {
            return "";
        }
    }

    public static int message(String code) {
        return switch (code) {
            case "invalid_phone" -> R.string.error_phone;
            case "wrong_code" -> R.string.error_wrong_code;
            case "code_expired" -> R.string.error_code_expired;
            case "too_many_tries" -> R.string.error_too_many;
            case "consent_text_changed" -> R.string.error_consent_text;
            case "already_requested" -> R.string.error_already_requested;
            default -> R.string.error_unknown;
        };
    }

    public static int message(Throwable failure) {
        return failure instanceof IOException ? R.string.error_offline : R.string.error_unknown;
    }

    private ApiClient() {
    }
}
