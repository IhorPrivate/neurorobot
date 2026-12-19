import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';

import { App } from '@/App';
import { applyLanguage } from '@/utils/language';

import '@/styles/global.scss';

const root = document.getElementById('root');
if (root === null) throw new Error('index.html has no #root element');

applyLanguage();

createRoot(root).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
