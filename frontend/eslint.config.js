import js from '@eslint/js';
import { defineConfig, globalIgnores } from 'eslint/config';
import reactHooks from 'eslint-plugin-react-hooks';
import globals from 'globals';
import tseslint from 'typescript-eslint';

// ---- architecture rules (docs/architecture.md section f) -----------------------------------------
// A later matching block replaces the whole option set of a rule, so every block repeats what
// still applies to its files.

/** Network libraries: only the service layer talks to the backend. */
const AXIOS = { name: 'axios', message: 'axios is imported only under src/services.' };
const STOMP = {
  name: '@stomp/stompjs',
  message: 'The STOMP client is imported only in src/services/realtimeClient.ts.',
};

/** Components and pages get data from hooks; they may still name a type of a service. */
const NO_SERVICES = {
  group: ['@/services', '@/services/**', '**/services', '**/services/**'],
  allowTypeImports: true,
  message: 'Components and pages call hooks, never services.',
};

/** Services, utils, constants and types stay free of React and of the layers above them. */
const NO_REACT = {
  group: ['react', 'react/**', 'react-dom', 'react-dom/**', 'react-router', 'react-router/**'],
  message: 'This layer has no React.',
};
const upperLayers = (...layers) => ({
  group: layers.flatMap((layer) => [`@/${layer}`, `@/${layer}/**`, `**/${layer}`, `**/${layer}/**`]),
  message: 'This layer does not import the layers above it.',
});

const restrict = (paths, patterns = []) => ({
  '@typescript-eslint/no-restricted-imports': ['error', { paths, patterns }],
});

export default defineConfig([
  globalIgnores(['dist', 'coverage', 'src/types/api.d.ts']),

  {
    files: ['**/*.{ts,tsx}'],
    extends: [
      js.configs.recommended,
      tseslint.configs.strictTypeChecked,
      tseslint.configs.stylisticTypeChecked,
      reactHooks.configs.flat.recommended,
    ],
    languageOptions: {
      ecmaVersion: 2023,
      globals: globals.browser,
      parserOptions: { projectService: true, tsconfigRootDir: import.meta.dirname },
    },
    rules: {
      // `Array<{ ... }>` stays allowed: the types copied from the contract documents use it.
      '@typescript-eslint/array-type': ['error', { default: 'array-simple' }],
      '@typescript-eslint/consistent-type-imports': ['error', { fixStyle: 'inline-type-imports' }],
      '@typescript-eslint/switch-exhaustiveness-check': 'error',
      '@typescript-eslint/no-unused-vars': ['error', { argsIgnorePattern: '^_', varsIgnorePattern: '^_' }],
      'react-hooks/exhaustive-deps': 'error',
    },
  },

  // Everything outside the service layer: no network library.
  // (Test doubles of src/test may fake them.)
  {
    files: ['src/**/*.{ts,tsx}'],
    ignores: ['src/services/**', 'src/test/**'],
    rules: restrict([AXIOS, STOMP]),
  },
  // Services: no React, nothing from the layers above; STOMP only in the one wrapper.
  {
    files: ['src/services/**/*.ts'],
    ignores: ['src/services/realtimeClient.ts'],
    rules: restrict([STOMP], [NO_REACT, upperLayers('hooks', 'context', 'components', 'pages', 'routes')]),
  },
  {
    files: ['src/services/realtimeClient.ts'],
    rules: restrict([], [NO_REACT, upperLayers('hooks', 'context', 'components', 'pages', 'routes')]),
  },
  // Output-only layers: no service calls.
  {
    files: ['src/components/**/*.{ts,tsx}', 'src/pages/**/*.{ts,tsx}'],
    ignores: ['**/*.test.{ts,tsx}'],
    rules: restrict([AXIOS, STOMP], [NO_SERVICES]),
  },
  // Pure layers: testable without a DOM.
  {
    files: ['src/utils/**/*.ts', 'src/constants/**/*.ts', 'src/types/**/*.ts'],
    ignores: ['**/*.test.ts'],
    rules: restrict(
      [AXIOS, STOMP],
      [NO_REACT, upperLayers('services', 'hooks', 'context', 'components', 'pages', 'routes')],
    ),
  },

  // Node scripts and this file: plain JavaScript, no type information.
  {
    files: ['**/*.{js,mjs}'],
    extends: [js.configs.recommended],
    languageOptions: { ecmaVersion: 2023, sourceType: 'module', globals: globals.node },
  },
]);
