import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { bootstrapApplication } from '@angular/platform-browser';
import { App } from './app';
import { sesionInterceptor } from './sesion';

bootstrapApplication(App, {
  providers: [provideHttpClient(withInterceptors([sesionInterceptor]))]
}).catch(console.error);
