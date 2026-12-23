package tn.chifaa.app.data;

import java.util.List;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** The endpoints used by the app. Retrofit writes the network code from this list. */
public interface Api {
    @POST("auth/code")
    Call<Models.CodeSent> sendCode(@Body Models.Phone phone);

    @POST("auth/verify")
    Call<Models.Verified> verify(@Body Models.Phone phone);

    @POST("auth/register")
    Call<Models.Verified> register(@Body Models.Registration registration);

    @GET("me")
    Call<Models.Profile> profile();

    @PUT("me")
    Call<Models.Profile> updateProfile(@Body Models.ProfileUpdate profile);

    @GET("me/consents")
    Call<List<Models.Consent>> consents();

    @POST("me/consents")
    Call<Void> giveConsent(@Body Models.ConsentGiven consent);

    @POST("me/consents/{id}/withdraw")
    Call<Void> withdrawConsent(@Path("id") String id);

    @GET("me/export")
    Call<ResponseBody> export(@Query("format") String format);

    @GET("me/requests")
    Call<List<Models.DataRequest>> requests();

    @POST("me/requests")
    Call<Models.DataRequest> request(@Body Models.NewRequest request);

    @GET("me/health")
    Call<Models.HealthProfile> health();

    @PUT("me/health")
    Call<Models.HealthProfile> saveHealth(@Body Models.HealthProfile health);

    @GET("me/health/checkins")
    Call<List<Models.Checkin>> checkins();

    @POST("me/health/checkins")
    Call<Models.Checkin> addCheckin(@Body Models.Checkin checkin);

    @GET("contents")
    Call<List<Models.SheetSummary>> sheets(@Query("language") String language, @Query("topic") String topic, @Query("q") String text);

    @GET("contents/{id}")
    Call<Models.Sheet> sheet(@Path("id") String id);

    @GET("organisations")
    Call<List<Models.Organisation>> organisations();

    @GET("help-resources")
    Call<List<Models.HelpResource>> helpResources();

    @POST("chat/messages")
    Call<Models.Exchange> ask(@Body Models.Question question);

    @GET("chat/sessions")
    Call<List<Models.ChatSession>> sessions();

    @GET("chat/sessions/{id}")
    Call<List<Models.Message>> messages(@Path("id") String id);

    @POST("chat/messages/{id}/feedback")
    Call<Void> rate(@Path("id") String id, @Body Models.Rating rating);

    @GET("game/modules")
    Call<List<Models.GameModule>> games(@Query("lang") String lang);

    @GET("game/modules/{id}")
    Call<Models.GameModule> game(@Path("id") String id, @Query("lang") String lang);

    @POST("game/modules/{id}/attempts")
    Call<Models.GameStarted> startGame(@Path("id") String id, @Body Models.Answers answers);

    @POST("game/attempts/{id}/finish")
    Call<Models.GameResult> finishGame(@Path("id") String id, @Query("lang") String lang, @Body Models.Answers answers);

    @GET("me/survey")
    Call<Models.SurveyState> surveyState();

    @POST("me/survey")
    Call<Void> sendSurvey(@Body Models.Survey survey);
}
