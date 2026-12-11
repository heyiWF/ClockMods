import { calendarEvents, expandCalendar } from './ical';
self.onmessage = ({ data }) => {
  try {
    const result = data.month
      ? expandCalendar(data.text, data.source, data.month, data.zone)
      : calendarEvents(data.text).size;
    self.postMessage({ result });
  } catch (error) {
    self.postMessage({ error: error instanceof Error ? error.message : 'invalid' });
  }
};
