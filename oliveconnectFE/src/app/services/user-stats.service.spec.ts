import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { API_BASE_URL } from '../api.config';
import { StatsQuery } from '../models/admin-stats.model';
import { UserStats } from '../models/user-stats.model';
import { UserStatsService } from './user-stats.service';

describe('UserStatsService', () => {
  let service: UserStatsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(UserStatsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('sends each supported period to the configured backend', () => {
    const periods: StatsQuery['period'][] = ['week', 'month', 'season', 'year', 'custom'];

    periods.forEach((period) => {
      const query: StatsQuery = period === 'custom'
        ? { period, from: '2026-10-01', to: '2026-10-31' }
        : { period };
      service.load(query).subscribe();

      const request = http.expectOne((req) => req.url === `${API_BASE_URL}/api/stats/me`
        && req.params.get('period') === period);
      expect(request.request.params.get('from')).toBe(period === 'custom' ? '2026-10-01' : null);
      expect(request.request.params.get('to')).toBe(period === 'custom' ? '2026-10-31' : null);
      request.flush({} as UserStats);
    });
  });

  it('forwards the mill and normalized granularity filters', () => {
    service.load({ period: 'month', granularity: 'WEEK', millId: 'mill-1' }).subscribe();

    const request = http.expectOne((req) => req.url === `${API_BASE_URL}/api/stats/me`);
    expect(request.request.params.get('period')).toBe('month');
    expect(request.request.params.get('granularity')).toBe('week');
    expect(request.request.params.get('millId')).toBe('mill-1');
    request.flush({} as UserStats);
  });
});
