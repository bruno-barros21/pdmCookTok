package com.example.chat;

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
public final class ChatListViewModel_Factory implements Factory<ChatListViewModel> {
  private final Provider<SocialRepository> socialRepositoryProvider;

  private final Provider<UserRepository> userRepositoryProvider;

  private final Provider<SessionManager> sessionManagerProvider;

  private ChatListViewModel_Factory(Provider<SocialRepository> socialRepositoryProvider,
      Provider<UserRepository> userRepositoryProvider,
      Provider<SessionManager> sessionManagerProvider) {
    this.socialRepositoryProvider = socialRepositoryProvider;
    this.userRepositoryProvider = userRepositoryProvider;
    this.sessionManagerProvider = sessionManagerProvider;
  }

  @Override
  public ChatListViewModel get() {
    return newInstance(socialRepositoryProvider.get(), userRepositoryProvider.get(), sessionManagerProvider.get());
  }

  public static ChatListViewModel_Factory create(
      Provider<SocialRepository> socialRepositoryProvider,
      Provider<UserRepository> userRepositoryProvider,
      Provider<SessionManager> sessionManagerProvider) {
    return new ChatListViewModel_Factory(socialRepositoryProvider, userRepositoryProvider, sessionManagerProvider);
  }

  public static ChatListViewModel newInstance(SocialRepository socialRepository,
      UserRepository userRepository, SessionManager sessionManager) {
    return new ChatListViewModel(socialRepository, userRepository, sessionManager);
  }
}
