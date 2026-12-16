import type { Messages } from '../schema'

export const enUS: Messages = {
  app: {
    name: 'Personal Blog Admin',
    shortName: 'Admin',
    siteName: 'Personal Blog',
  },
  layout: {
    currentUser: 'Signed-in user: {username}',
  },
  meta: {
    login: 'Admin Sign In',
    dashboard: 'Workbench',
    notFound: 'Page Not Found',
  },
  common: {
    skipToMain: 'Skip to main content',
    loading: 'Loading…',
    retry: 'Retry',
    retrying: 'Retrying…',
    logout: 'Sign out',
    loggingOut: 'Signing out…',
    requestId: 'Request ID',
    errorCode: 'Error code',
  },
  theme: {
    triggerLabel: 'Appearance: {mode}',
    menuLabel: 'Appearance mode',
    modes: {
      system: 'Follow system',
      light: 'Light',
      dark: 'Dark',
    },
  },
  login: {
    eyebrow: 'Administrator Access',
    title: 'Admin Sign In',
    subtitle: 'Sign in with an administrator account to manage the personal blog.',
    username: {
      label: 'Username',
      placeholder: 'Enter the administrator username',
      required: 'Please enter a username',
      max: 'The username cannot exceed 64 characters',
    },
    password: {
      label: 'Password',
      placeholder: 'Enter your password',
      required: 'Please enter your password',
      show: 'Show password',
      hide: 'Hide password',
    },
    submit: 'Sign in',
    submitting: 'Signing in…',
    retry: 'Retry sign in',
    errorTitle: 'Sign-in failed',
    verifyFailed: 'Signed in, but identity verification failed. Please sign in again.',
    memoryHint:
      'For security, your credential is kept only in this page’s memory. Refreshing or closing the page requires signing in again.',
    footer: 'Authorized administrators only.',
    notices: {
      required: 'Please sign in with an administrator account before opening the workbench.',
      expired: 'Your session has expired. Please sign in again.',
      loggedOut: 'You have been signed out safely.',
    },
  },
  dashboard: {
    title: 'Workbench',
    subtitle: 'Review the current administrator identity and session status.',
    account: {
      title: 'Current Administrator',
      description: 'The details below come from the real response of the server identity endpoint.',
      username: 'Username',
      role: 'Role',
      roleAdmin: 'Administrator (ADMIN)',
      roleUnknown: 'Unknown role',
      verified: 'Verified',
      expiresAt: 'Credential expiry',
      expiresHint: 'Sign in again after it expires',
      signedInAt: 'Signed in on this page',
      tokenStorage: 'Credential storage',
      tokenStorageValue: 'This page’s memory only (never stored locally)',
    },
    refresh: 'Verify identity again',
    refreshing: 'Verifying…',
    verifySuccess: 'Identity verified ({time}).',
    verifyError: {
      title: 'Unable to verify session',
      description:
        'The server could not confirm the current identity. Check the network or backend service and retry, or sign out and sign in again.',
    },
    refreshError: {
      title: 'Identity verification failed',
      description:
        'The latest verification did not succeed. The last verified session details are still shown below. Please retry.',
    },
    logoutError: {
      title: 'Sign-out failed',
      description:
        'The server could not be notified to revoke this session. You are still signed in on this page. Please retry signing out.',
    },
    session: {
      title: 'Session & Security',
      description: 'The credential is sent with requests as a Bearer token and kept only in this page’s memory.',
      pointMemory: 'Refreshing or closing the page requires signing in again.',
      pointRevoke: 'Signing out immediately revokes every session of this account.',
    },
    upcoming: {
      title: 'Modules',
      description:
        'Content management, media library, comment and guestbook moderation, and site settings will be added to this workbench in later phases. Only real session data from the API is shown; no mock data is included.',
    },
  },
  notFound: {
    title: 'Page Not Found',
    description: 'The page you requested does not exist or has been moved. Check the address and try again.',
    backDashboard: 'Back to workbench',
    goLogin: 'Go to sign in',
  },
  roles: {
    ADMIN: 'Administrator',
  },
  errors: {
    invalidCredentials: 'Incorrect username or password. Please check and try again.',
    unauthorized: 'Your session has expired. Please sign in again.',
    validation: 'The submitted content is invalid. Please check and try again.',
    rateLimited: 'Too many attempts. Please wait a moment and try again.',
    forbidden: 'This account is not allowed to perform this action.',
    network: 'Unable to reach the server. Check your network or confirm the backend service is running, then retry.',
    timeout: 'The request timed out. Check your network and try again.',
    internal: 'The server could not process the request. Please try again later.',
    invalidResponse: 'The server returned an unrecognized response. Please try again later.',
    unknown: 'An unexpected error occurred. Please try again later.',
  },
}
