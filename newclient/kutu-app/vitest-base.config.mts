import { defineConfig } from 'vitest/config';

export default defineConfig({
  test: {
    server: {
      deps: {
        inline: ['@ionic/angular', '@ionic/angular/common', '@ionic/core']
      }
    }
  }
});
