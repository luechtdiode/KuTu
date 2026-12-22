import { HttpErrorResponse } from '@angular/common/http';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { AlertController, ModalController, NavController, ToastController } from '@ionic/angular';
import { throwError } from 'rxjs';

import { CompetitionAdminOverviewPage } from './competition-admin-overview.page';
import { AdminBackendService } from '../services/admin-backend.service';
import { SecretService } from '../services/secret.service';

const UUID = 'b3f0a5f2-6a4a-4f7c-9c1e-2f9b0a1c2d3e';

describe('CompetitionAdminOverviewPage token validation', () => {
  let page: CompetitionAdminOverviewPage;
  let removedSecrets: string[];
  let navigations: string[];
  let toastMessages: string[];

  const build = (error: HttpErrorResponse) => {
    removedSecrets = [];
    navigations = [];
    toastMessages = [];

    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: { get: () => UUID } } }
        },
        {
          provide: SecretService,
          useValue: {
            getSecret: () => ({ uuid: UUID, titel: 'Wettkampf', datum: '2025-01-01', secret: 'token' }),
            removeSecret: (uuid: string) => removedSecrets.push(uuid)
          }
        },
        {
          provide: AdminBackendService,
          useValue: { isTokenExpired: () => throwError(() => error) }
        },
        { provide: AlertController, useValue: {} },
        {
          provide: ToastController,
          useValue: {
            create: ({ message }: { message: string }) => {
              toastMessages.push(message);
              return Promise.resolve({ present: () => Promise.resolve() });
            }
          }
        },
        { provide: NavController, useValue: { navigateRoot: (path: string) => navigations.push(path) } },
        { provide: ModalController, useValue: {} }
      ]
    });

    page = TestBed.runInInjectionContext(() => new CompetitionAdminOverviewPage());
  };

  beforeEach(() => {
    TestBed.resetTestingModule();
  });

  it('removes the stored secret and navigates away on HTTP 401', async () => {
    build(new HttpErrorResponse({ status: 401 }));

    await page.ionViewWillEnter();

    expect(removedSecrets).toEqual([UUID]);
    expect(navigations).toEqual(['/admin/competitions']);
    expect(toastMessages[0]).toContain('abgelaufen');
  });

  it('keeps the stored secret and page on server errors', async () => {
    build(new HttpErrorResponse({ status: 503 }));

    await page.ionViewWillEnter();

    expect(removedSecrets).toEqual([]);
    expect(navigations).toEqual([]);
    expect(toastMessages[0]).toContain('nicht überprüft werden');
    expect(page.loading()).toBe(false);
  });

  it('keeps the stored secret and page when the server is unreachable', async () => {
    build(new HttpErrorResponse({ status: 0 }));

    await page.ionViewWillEnter();

    expect(removedSecrets).toEqual([]);
    expect(navigations).toEqual([]);
    expect(toastMessages[0]).toContain('nicht überprüft werden');
    expect(page.loading()).toBe(false);
  });
});
