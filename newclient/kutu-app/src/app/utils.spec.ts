import { toDateString } from './utils';

describe('toDateString', () => {
  it('keeps the UTC calendar date for server ISO date strings', () => {
    expect(toDateString('2010-05-05T00:00:00.000+0000')).toBe('2010-05-05');
    expect(toDateString('2010-05-05T00:00:00.000Z')).toBe('2010-05-05');
    expect(toDateString('2010-01-15T00:00:00.000+0000')).toBe('2010-01-15');
  });

  it('keeps the date for date-only strings', () => {
    expect(toDateString('2010-05-05')).toBe('2010-05-05');
  });

  it('converts epoch milliseconds to a UTC calendar date', () => {
    expect(toDateString('1273017600000')).toBe('2010-05-05');
  });
});
