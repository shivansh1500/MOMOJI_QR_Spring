import axios from 'axios';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:5001/api';

export const api = axios.create({
  baseURL: 'http://localhost:5001/api' ,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json'
  }
});
