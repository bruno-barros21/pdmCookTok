package com.example.chat;

import androidx.lifecycle.SavedStateHandle;
import com.example.data.RecipeRepository;
import com.example.data.SessionManager;
import com.example.data.SocialRepository;
import com.example.data.UserRepository;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Provider;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;

@ScopeMetadata
@QualifierMetadata
@DaggerGenerated
@Generated(
    value = "dagger.internal.codegen.ComponentProcessor",
    comments = "https://dagger.dev"
)
@SuppressWarnings({
    "unchecked",
    "rawtypes",
    "KotlinInternal",
    "KotlinInternalInJava",
    "cast",
    "deprecation",
    "nullness:initialization.field.uninitialized"
})
public final class ChatThreadViewModel_Factory implements Factory<ChatThreadViewModel> {
  private final Provider<SavedStateHandle> savedStateHandleProvider;

  private final Provider<SocialRepository> socialRepositoryProvider;

  private final Provider<UserRepository> userRepositoryProvider;

  private final Provider<RecipeRepository> recipeRepositoryProvider;

  private final Provider<SessionManager> sessionManagerProvider;

  private ChatThreadViewModel_Factory(Provider<SavedStateHandle> savedStateHandleProvider,
      Provider<SocialRepository> socialRepositoryProvider,
      Provider<UserRepository> userRepositoryProvider,
      Provider<RecipeRepository> recipeRepositoryProvider,
      Provider<SessionManager> sessionManagerProvider) {
    this.savedStateHandleProvider = savedStateHandleProvider;
    this.socialRepositoryProvider = socialRepositoryProvider;
    this.userRepositoryProvider = userRepositoryProvider;
    this.recipeRepositoryProvider = recipeRepositoryProvider;
    this.sessionManagerProvider = sessionManagerProvider;
  }

  @Override
  public ChatThreadViewModel get() {
    return newInstance(savedStateHandleProvider.get(), socialRepositoryProvider.get(), userRepositoryProvider.get(), recipeRepositoryProvider.get(), sessionManagerProvider.get());
  }

  public static ChatThreadViewModel_Factory create(
      Provider<SavedStateHandle> savedStateHandleProvider,
      Provider<SocialRepository> socialRepositoryProvider,
      Provider<UserRepository> userRepositoryProvider,
      Provider<RecipeRepository> recipeRepositoryProvider,
      Provider<SessionManager> sessionManagerProvider) {
    return new ChatThreadViewModel_Factory(savedStateHandleProvider, socialRepositoryProvider, userRepositoryProvider, recipeRepositoryProvider, sessionManagerProvider);
  }

  public static ChatThreadViewModel newInstance(SavedStateHandle savedStateHandle,
      SocialRepository socialRepository, UserRepository userRepository,
      RecipeRepository recipeRepository, SessionManager sessionManager) {
    return new ChatThreadViewModel(savedStateHandle, socialRepository, userRepository, recipeRepository, sessionManager);
  }
}
