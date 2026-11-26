import { useEffect, useState } from 'preact/hooks';
import { app, type AppState } from '../app/core';

export function useHasCloudUser(account: AppState['account']): boolean {
  const auth = app.fb?.kit.auth;
  const [hasUser, setHasUser] = useState(() => Boolean(auth?.currentUser));
  useEffect(() => auth?.onAuthStateChanged((user) => setHasUser(Boolean(user))), [auth]);
  return auth ? hasUser : account !== 'none';
}

export function waitMessageKey(online: boolean, hasUser: boolean) {
  if (!online) return 'wait.signal';
  return hasUser ? 'wait.cloud_pending' : 'wait.sign_in';
}
