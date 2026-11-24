// Start up: fonts, the theme, the app core, then the shell and the screen for the current route.
import { render } from 'preact';
import 'virtual:app-theme.css';
import './ui/tokens.css';
import './app/fonts.css'; // Exhibit Relay's fonts (bundled): Newsreader, Public Sans, Courier Prime
import 'virtual:er-colours.css';
import './ui/er.css'; // Exhibit Relay's colours, the number tag, the index card, the ledger and the string
import './ui/tapGuard';
import { start } from './app/core';
import { t } from './app/copy';
import { App } from './app/App';
import { startMessage } from './app/startMessage';
import { startOffline } from './app/offline';

start().then(() => { render(<App />, document.getElementById('app')!); void startOffline(); }).catch((e) => {
  document.getElementById('app')!.textContent = startMessage(e) ?? t('err.start');
  console.error(e);
});
