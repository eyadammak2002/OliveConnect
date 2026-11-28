export interface WeatherBundle {
  orchardId: string;
  orchardName: string;
  location: string;
  latitude: number;
  longitude: number;
  updatedAt: string;
  current: CurrentWeather;
  hourly: HourlyForecast[];
  daily: DailyForecast[];
  recommendations: AgriculturalRecommendation[];
  alerts: WeatherAlert[];
}

export interface CurrentWeather {
  time: string;
  temperature: number;
  feelsLike: number;
  minTemperature: number;
  maxTemperature: number;
  condition: string;
  weatherCode: number;
  humidity: number;
  windSpeed: number;
  windDirection: number;
  precipitationProbability: number;
  precipitation: number;
  pressure: number;
  uvIndex: number;
  sunrise: string;
  sunset: string;
}

export interface HourlyForecast {
  time: string;
  temperature: number;
  precipitationProbability: number;
  precipitation: number;
  humidity: number;
  windSpeed: number;
  weatherCode: number;
  condition: string;
}

export interface DailyForecast {
  date: string;
  minTemperature: number;
  maxTemperature: number;
  weatherCode: number;
  condition: string;
  precipitation: number;
  precipitationProbability: number;
  humidity: number;
  windSpeed: number;
  uvIndex: number;
  sunrise: string;
  sunset: string;
}

export interface AgriculturalRecommendation {
  id: string;
  title: string;
  description: string;
  priority: 'low' | 'medium' | 'high' | 'critical';
  generatedAt: string;
  action: string;
}

export interface WeatherAlert {
  id: string;
  type: string;
  orchardName: string;
  description: string;
  severity: 'low' | 'medium' | 'high' | 'critical';
  generatedAt: string;
  prevention: string;
}

export interface OrchardWeather {
  orchardId: string;
  orchardName: string;
  location: string;
  latitude: number;
  longitude: number;
  current: CurrentWeather;
  alerts: WeatherAlert[];
}
